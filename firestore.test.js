const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_101";
const BOB_UID = "bob_uid_202";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validReportPayload(uid, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    title: "SSI Disability Appeal Chronology",
    category: "ADVOCACY",
    executiveSummary: "Chronological record of medical evaluations and filings from 2024 to 2025.",
    sourceNotes: "2024-01-12 Filed initial request. 2024-03-04 Clinic visit.",
    gapsAndConflicts: ["Missing neurology notes between April and June 2024"],
    keyEntities: ["Dr. Patel", "SSA Field Office"],
    dateRangeLabel: "Jan 2024 - Mar 2025",
    eventCount: 2,
    createdAt: now,
    updatedAt: now,
  };
}

function validEventPayload(uid, reportId, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    reportId,
    sortKey: "2024-01-12",
    displayDate: "January 12, 2024",
    title: "Initial Request Submitted",
    description: "Submitted initial disability paperwork with supporting medical release.",
    sourceRef: "Intake confirmation receipt",
    significance: "CRITICAL",
    participants: ["SSA Field Office"],
    verified: false,
    createdAt: now,
    updatedAt: now,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user cannot read or write reports or events", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("reports").get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("reports")
      .doc("rep_1")
      .set(validReportPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("reports")
      .doc("rep_1")
      .collection("events")
      .get()
  );
});

test("Owner can atomically batch-create report and events, list them, and perform partial updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const reportRef = aliceDb.collection("users").doc(ALICE_UID).collection("reports").doc("rep_1");
  const eventRef = reportRef.collection("events").doc("evt_1");

  const batch = aliceDb.batch();
  batch.set(reportRef, validReportPayload(ALICE_UID));
  batch.set(eventRef, validEventPayload(ALICE_UID, "rep_1"));
  await assertSucceeds(batch.commit());

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("reports").get());
  await assertSucceeds(reportRef.collection("events").get());

  // Toggle verified flag on event
  await assertSucceeds(
    eventRef.update({
      verified: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Update report summary & eventCount
  await assertSucceeds(
    reportRef.update({
      executiveSummary: "Updated narrative summary.",
      eventCount: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Cross-user access is strictly denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).collection("reports").doc("rep_1").set(validReportPayload(ALICE_UID));
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("reports")
      .doc("rep_1")
      .collection("events")
      .doc("evt_1")
      .set(validEventPayload(ALICE_UID, "rep_1"));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("reports").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("reports").doc("rep_1").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("reports").doc("rep_1").update({
      title: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("reports")
      .doc("rep_1")
      .collection("events")
      .doc("evt_1")
      .delete()
  );
});

test("Rejects orphan events, invalid @DocumentId injection, immutable field mutation, and future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const reportRef = aliceDb.collection("users").doc(ALICE_UID).collection("reports").doc("rep_1");

  // Reject creating event without parent report
  await assertFails(
    reportRef.collection("events").doc("evt_orphan").set(validEventPayload(ALICE_UID, "rep_1"))
  );

  // Reject extra @DocumentId 'id' field on create
  const withId = { ...validReportPayload(ALICE_UID), id: "rep_1" };
  await assertFails(reportRef.set(withId));

  // Reject future timestamp (> request.time)
  const futurePayload = validReportPayload(ALICE_UID, new Date(Date.now() + 60000));
  await assertFails(reportRef.set(futurePayload));

  // Create valid report, then reject mutating createdAt or userId
  await assertSucceeds(reportRef.set(validReportPayload(ALICE_UID)));
  await assertFails(
    reportRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    reportRef.update({
      userId: BOB_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
