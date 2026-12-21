package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.ChronologyEvent
import com.example.data.model.ChronologyReport
import com.example.data.model.EventSignificance
import com.example.data.model.GeneratedChronologyDraft
import com.example.data.model.ReportCategory
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ChronologyRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireAuthorizedUser(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before accessing chronology reports.")
        check(uid == expectedUserId) { "Signed-in account changed; refusing cross-user operation." }
        return uid
    }

    private fun reportsCollection(userId: String) =
        db.collection("users").document(userId).collection("reports")

    private fun eventsCollection(userId: String, reportId: String) =
        reportsCollection(userId).document(reportId).collection("events")

    fun observeReports(userId: String): Flow<List<ChronologyReport>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank." }
        val path = "users/$userId/reports"
        emitAll(
            reportsCollection(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChronologyReport::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeReport(userId: String, reportId: String): Flow<ChronologyReport?> = flow {
        require(userId.isNotBlank() && reportId.isNotBlank()) { "Report path parameters must not be blank." }
        val path = "users/$userId/reports/$reportId"
        emitAll(
            reportsCollection(userId).document(reportId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            ChronologyReport::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeEvents(userId: String, reportId: String): Flow<List<ChronologyEvent>> = flow {
        require(userId.isNotBlank() && reportId.isNotBlank()) { "Event path parameters must not be blank." }
        val path = "users/$userId/reports/$reportId/events"
        emitAll(
            eventsCollection(userId, reportId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChronologyEvent::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareBy<ChronologyEvent> { it.sortKey }.thenBy { it.createdAt?.seconds ?: 0L })
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveGeneratedReport(
        userId: String,
        draft: GeneratedChronologyDraft,
        sourceNotes: String
    ): Result<String> {
        var path = "users/$userId/reports"
        return try {
            val uid = requireAuthorizedUser(userId)
            val reportRef = reportsCollection(uid).document()
            val reportId = reportRef.id
            path = reportRef.path

            val boundedEvents = draft.events.take(400)
            val reportModel = ChronologyReport(
                userId = uid,
                title = draft.title.trim().take(200).ifEmpty { "Chronology Report" },
                category = draft.category.name,
                executiveSummary = draft.executiveSummary.trim().take(8000),
                sourceNotes = sourceNotes.trim().take(30000),
                gapsAndConflicts = draft.gapsAndConflicts,
                keyEntities = draft.keyEntities,
                dateRangeLabel = draft.dateRangeLabel.trim().take(160),
                eventCount = boundedEvents.size.toLong()
            )

            val batch = db.batch()
            batch.set(reportRef, reportModel.toCreateMap(uid))

            boundedEvents.forEach { evt ->
                val eventRef = eventsCollection(uid, reportId).document()
                val eventModel = ChronologyEvent(
                    userId = uid,
                    reportId = reportId,
                    sortKey = evt.sortKey,
                    displayDate = evt.displayDate,
                    title = evt.title,
                    description = evt.description,
                    sourceRef = evt.sourceRef,
                    significance = evt.significance.name,
                    participants = evt.participants,
                    verified = false
                )
                batch.set(eventRef, eventModel.toCreateMap(uid, reportId))
            }

            batch.commit().await()
            Result.success(reportId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun appendGeneratedEvents(
        userId: String,
        reportId: String,
        currentEventCount: Int,
        draft: GeneratedChronologyDraft,
        appendedNotes: String,
        existingNotes: String
    ): Result<Int> {
        var path = "users/$userId/reports/$reportId"
        return try {
            val uid = requireAuthorizedUser(userId)
            require(reportId.isNotBlank()) { "Report ID must not be blank." }
            val reportRef = reportsCollection(uid).document(reportId)
            path = reportRef.path

            val newEvents = draft.events.take((500 - currentEventCount).coerceAtLeast(0))
            val combinedNotes = buildString {
                if (existingNotes.isNotBlank()) appendLine(existingNotes.trim())
                if (appendedNotes.isNotBlank()) {
                    if (isNotEmpty()) appendLine("\n--- Added Notes ---")
                    append(appendedNotes.trim())
                }
            }.take(30000)

            val batch = db.batch()
            newEvents.forEach { evt ->
                val eventRef = eventsCollection(uid, reportId).document()
                val eventModel = ChronologyEvent(
                    userId = uid,
                    reportId = reportId,
                    sortKey = evt.sortKey,
                    displayDate = evt.displayDate,
                    title = evt.title,
                    description = evt.description,
                    sourceRef = evt.sourceRef,
                    significance = evt.significance.name,
                    participants = evt.participants,
                    verified = false
                )
                batch.set(eventRef, eventModel.toCreateMap(uid, reportId))
            }

            val updatedCount = (currentEventCount + newEvents.size).coerceIn(0, 500)
            batch.update(
                reportRef,
                mapOf(
                    "sourceNotes" to combinedNotes,
                    "eventCount" to updatedCount,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(newEvents.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateReportSummary(
        userId: String,
        reportId: String,
        title: String,
        category: ReportCategory,
        executiveSummary: String
    ): Result<Unit> {
        val path = "users/$userId/reports/$reportId"
        return try {
            val uid = requireAuthorizedUser(userId)
            val cleanTitle = title.trim().take(200)
            require(cleanTitle.isNotEmpty()) { "Report title cannot be empty." }
            reportsCollection(uid).document(reportId).update(
                mapOf(
                    "title" to cleanTitle,
                    "category" to category.name,
                    "executiveSummary" to executiveSummary.trim().take(8000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addManualEvent(
        userId: String,
        reportId: String,
        currentEventCount: Int,
        sortKey: String,
        displayDate: String,
        title: String,
        description: String,
        sourceRef: String,
        significance: EventSignificance,
        participants: List<String>
    ): Result<Unit> {
        val path = "users/$userId/reports/$reportId/events"
        return try {
            val uid = requireAuthorizedUser(userId)
            require(reportId.isNotBlank()) { "Report ID cannot be blank." }
            val cleanTitle = title.trim().take(200)
            val cleanDesc = description.trim().take(4000)
            require(cleanTitle.isNotEmpty() && cleanDesc.isNotEmpty()) {
                "Event title and description are required."
            }

            val reportRef = reportsCollection(uid).document(reportId)
            val eventRef = eventsCollection(uid, reportId).document()
            val eventModel = ChronologyEvent(
                userId = uid,
                reportId = reportId,
                sortKey = sortKey.trim().take(40).ifEmpty { "0000-00-00" },
                displayDate = displayDate.trim().take(80).ifEmpty { "Date Unspecified" },
                title = cleanTitle,
                description = cleanDesc,
                sourceRef = sourceRef.trim().take(240),
                significance = significance.name,
                participants = participants,
                verified = true
            )

            val batch = db.batch()
            batch.set(eventRef, eventModel.toCreateMap(uid, reportId))
            batch.update(
                reportRef,
                mapOf(
                    "eventCount" to (currentEventCount + 1).coerceIn(0, 500),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleEventVerified(
        userId: String,
        reportId: String,
        eventId: String,
        verified: Boolean
    ): Result<Unit> {
        val path = "users/$userId/reports/$reportId/events/$eventId"
        return try {
            val uid = requireAuthorizedUser(userId)
            eventsCollection(uid, reportId).document(eventId).update(
                mapOf(
                    "verified" to verified,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateEvent(
        userId: String,
        reportId: String,
        eventId: String,
        sortKey: String,
        displayDate: String,
        title: String,
        description: String,
        sourceRef: String,
        significance: EventSignificance,
        participants: List<String>,
        verified: Boolean
    ): Result<Unit> {
        val path = "users/$userId/reports/$reportId/events/$eventId"
        return try {
            val uid = requireAuthorizedUser(userId)
            val cleanTitle = title.trim().take(200)
            val cleanDesc = description.trim().take(4000)
            require(cleanTitle.isNotEmpty() && cleanDesc.isNotEmpty()) {
                "Event title and description cannot be empty."
            }
            eventsCollection(uid, reportId).document(eventId).update(
                mapOf(
                    "sortKey" to sortKey.trim().take(40).ifEmpty { "0000-00-00" },
                    "displayDate" to displayDate.trim().take(80).ifEmpty { "Date Unspecified" },
                    "title" to cleanTitle,
                    "description" to cleanDesc,
                    "sourceRef" to sourceRef.trim().take(240),
                    "significance" to significance.name,
                    "participants" to participants.map { it.trim().take(100) }.filter { it.isNotEmpty() }.take(20),
                    "verified" to verified,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteEvent(
        userId: String,
        reportId: String,
        eventId: String,
        currentEventCount: Int
    ): Result<Unit> {
        val path = "users/$userId/reports/$reportId/events/$eventId"
        return try {
            val uid = requireAuthorizedUser(userId)
            val reportRef = reportsCollection(uid).document(reportId)
            val eventRef = eventsCollection(uid, reportId).document(eventId)
            val batch = db.batch()
            batch.delete(eventRef)
            batch.update(
                reportRef,
                mapOf(
                    "eventCount" to (currentEventCount - 1).coerceIn(0, 500),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteReport(userId: String, reportId: String): Result<Unit> {
        val path = "users/$userId/reports/$reportId"
        return try {
            val uid = requireAuthorizedUser(userId)
            val reportRef = reportsCollection(uid).document(reportId)
            val eventDocs = eventsCollection(uid, reportId).get().await()
            // Chunk deletes cleanly to stay under 500 operations per WriteBatch
            val allRefs = eventDocs.documents.map { it.reference } + reportRef
            allRefs.chunked(450).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { ref -> batch.delete(ref) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
