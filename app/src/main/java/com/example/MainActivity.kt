package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.ChronologyAiService
import com.example.data.firebase.ChronologyRepository
import com.example.data.firebase.configureAppCheck
import com.example.data.prefs.AccessibilityPreferences
import com.example.data.prefs.AccessibilityPrefsRepository
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ReportDetailScreen
import com.example.ui.screens.ReportsHomeScreen
import com.example.ui.theme.ChronologyTheme
import com.example.ui.viewmodel.ReportDetailViewModel
import com.example.ui.viewmodel.ReportsListViewModel
import com.example.util.authStateFlow
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure App Check with launch intent before any UI, ViewModels, or Firebase operations
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val prefsRepo = remember(context) { AccessibilityPrefsRepository(context.applicationContext) }
            val prefs by prefsRepo.preferences.collectAsStateWithLifecycle(
                initialValue = AccessibilityPreferences()
            )
            val scope = rememberCoroutineScope()

            ChronologyTheme(highContrast = prefs.highContrast) {
                AppNavigation(
                    highContrast = prefs.highContrast,
                    speechRate = prefs.speechRate,
                    onToggleHighContrast = {
                        scope.launch { prefsRepo.setHighContrast(!prefs.highContrast) }
                    },
                    onChangeSpeechRate = { newRate ->
                        scope.launch { prefsRepo.setSpeechRate(newRate) }
                    }
                )
            }
        }
    }
}

@Composable
fun AppNavigation(
    highContrast: Boolean,
    speechRate: Float,
    onToggleHighContrast: () -> Unit,
    onChangeSpeechRate: (Float) -> Unit,
    auth: FirebaseAuth = Firebase.auth
) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(
            highContrast = highContrast,
            onToggleHighContrast = onToggleHighContrast,
            onAuthSuccess = { /* AuthStateListener updates currentUser reactively */ }
        )
    } else {
        val uid = user.uid
        key(uid) {
            var selectedReportId by rememberSaveable(uid) { mutableStateOf<String?>(null) }

            if (selectedReportId == null) {
                val listViewModel: ReportsListViewModel = viewModel(
                    key = uid,
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY]) {
                                "APPLICATION_KEY missing from CreationExtras"
                            }
                            val dbId = app.getString(R.string.firestore_database_id)
                            val db = FirebaseFirestore.getInstance(dbId)
                            ReportsListViewModel(
                                repository = ChronologyRepository(db),
                                aiService = ChronologyAiService(),
                                currentUserId = uid
                            )
                        }
                    }
                )
                ReportsHomeScreen(
                    viewModel = listViewModel,
                    userEmail = user.email,
                    highContrast = highContrast,
                    onToggleHighContrast = onToggleHighContrast,
                    onOpenReport = { reportId -> selectedReportId = reportId }
                )
            } else {
                val reportId = selectedReportId!!
                val detailViewModel: ReportDetailViewModel = viewModel(
                    key = "$uid:$reportId",
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY]) {
                                "APPLICATION_KEY missing from CreationExtras"
                            }
                            val dbId = app.getString(R.string.firestore_database_id)
                            val db = FirebaseFirestore.getInstance(dbId)
                            ReportDetailViewModel(
                                repository = ChronologyRepository(db),
                                aiService = ChronologyAiService(),
                                currentUserId = uid,
                                reportId = reportId
                            )
                        }
                    }
                )
                ReportDetailScreen(
                    viewModel = detailViewModel,
                    speechRate = speechRate,
                    onChangeSpeechRate = onChangeSpeechRate,
                    onBack = { selectedReportId = null }
                )
            }
        }
    }
}
