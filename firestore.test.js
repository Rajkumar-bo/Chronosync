const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

function validSchedulePayload(ts = new Date(Date.now() - 2000)) {
  return {
    title: "Algorithms Lecture",
    notes: "Room 302, bring lab notebook",
    tagId: "college",
    timeMinutes: 540,
    durationMinutes: 60,
    enabled: true,
    autoAlarm: true,
    autoTimer: false,
    sortOrder: 0,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validTagPayload(ts = new Date(Date.now() - 2000)) {
  return {
    name: "Exam Sprint",
    colorName: "crimson",
    permanent: false,
    expiresAtMillis: Date.now() + 86400000,
    durationHours: 24,
    sortOrder: 3,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validAlarmPayload(ts = new Date(Date.now() - 2000)) {
  return {
    label: "Algorithms Lecture",
    timeMinutes: 530,
    enabled: true,
    fromSchedule: true,
    scheduleId: "sched_1",
    tagId: "college",
    repeatDaily: true,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validTimerPayload(ts = new Date(Date.now() - 2000)) {
  return {
    label: "Pomodoro Focus",
    durationSeconds: 1500,
    selectedForBatch: true,
    fromSchedule: false,
    scheduleId: "",
    groupName: "Study Stack",
    createdAt: ts,
    updatedAt: ts,
  };
}

function validPreferencesPayload(ts = new Date(Date.now() - 2000)) {
  return {
    collegeColorName: "Cobalt",
    vacationColorName: "Coral",
    addItemColorName: "Emerald",
    alarmsColorName: "Amber",
    timersColorName: "Cyan",
    aiColorName: "Violet",
    settingsColorName: "Slate",
    tagsColorName: "Magenta",
    autoAlarmEnabled: true,
    autoAlarmLeadMinutes: 10,
    autoTimerEnabled: false,
    autoSyncEnabled: true,
    darkTheme: true,
    createdAt: ts,
    updatedAt: ts,
  };
}

test("Unauthenticated users cannot read or write any user collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/schedules`).get());
  await assertFails(
    unauthDb.doc(`users/${ALICE_UID}/schedules/sched_1`).set(validSchedulePayload())
  );
  await assertFails(
    unauthDb.doc(`users/${ALICE_UID}/settings/preferences`).set(validPreferencesPayload())
  );
});

test("Schedules: owner CRUD, partial update, reorder, and negative security bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Create permanent schedule succeeds
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/schedules/sched_1`).set(validSchedulePayload(created))
  );

  // Create temporary schedule matching ChronoRepository.addScheduleItem exact payload succeeds
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/schedules/sched_temp_1`).set({
      title: "DSTL PUT Seated Block 1: Group Theory & Normal Subgroups",
      notes: "seated; timed practice & 1-line summary per question",
      tagId: "tag_dstlput_1",
      timeMinutes: 515,
      durationMinutes: 30,
      enabled: true,
      autoAlarm: true,
      autoTimer: false,
      sortOrder: 1,
      completedDate: "",
      permanent: false,
      expiresAtMillis: Date.now() + 48 * 3600000,
      durationHours: 48,
      createdAt: created,
      updatedAt: created,
    })
  );

  // List succeeds for owner, fails for other user
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/schedules`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/schedules`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/schedules/sched_1`).get());

  // Partial update (time, enabled, sortOrder, completedDate, permanent/temporary) succeeds
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/schedules/sched_1`).update({
      timeMinutes: 600,
      enabled: false,
      sortOrder: 2,
      completedDate: "2026-11-28",
      permanent: false,
      durationHours: 24,
      expiresAtMillis: Date.now() + 86400000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject invalid temporary schedule fields
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/schedules/sched_1`).update({
      permanent: "yes",
      updatedAt: new Date(Date.now() - 900),
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/schedules/sched_1`).update({
      durationHours: 999999,
      updatedAt: new Date(Date.now() - 900),
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/schedules/sched_1`).update({
      expiresAtMillis: -5,
      updatedAt: new Date(Date.now() - 900),
    })
  );

  // Reject invalid completedDate type or oversized string
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/schedules/sched_1`).update({
      completedDate: 20261128,
      updatedAt: new Date(Date.now() - 800),
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/schedules/sched_1`).update({
      completedDate: "2026-11-28-extra-overflow",
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/schedules/sched_1`).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject shadow/ghost field injection & @DocumentId 'id' field
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/schedules/sched_2`).set({
      ...validSchedulePayload(created),
      id: "sched_2",
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/schedules/sched_3`).set({
      ...validSchedulePayload(created),
      isAdmin: true,
    })
  );

  // Reject future timestamp & out-of-range timeMinutes
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/schedules/sched_4`).set(
      validSchedulePayload(new Date(Date.now() + 60000))
    )
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/schedules/sched_5`).set({
      ...validSchedulePayload(created),
      timeMinutes: 2000,
    })
  );

  // Owner can delete, Bob cannot delete
  await assertFails(bobDb.doc(`users/${ALICE_UID}/schedules/sched_1`).delete());
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/schedules/sched_1`).delete());
});

test("Custom Tags, Alarms, Timers, and Settings preferences validate and isolate per user", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Custom Tag
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/tags/tag_1`).set(validTagPayload(created))
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/tags/tag_1`).update({
      colorName: "emerald",
      permanent: true,
      expiresAtMillis: 0,
      durationHours: 0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobDb.doc(`users/${ALICE_UID}/tags/tag_1`).get());

  // Alarm
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/alarms/alarm_1`).set(validAlarmPayload(created))
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/alarms/alarm_1`).update({
      enabled: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/alarms/alarm_1`).update({
      enabled: "yes",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Timer
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/timers/timer_1`).set(validTimerPayload(created))
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/timers/timer_1`).update({
      selectedForBatch: false,
      durationSeconds: 300,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/timers/timer_bad`).set({
      ...validTimerPayload(created),
      durationSeconds: 0,
    })
  );

  // Settings / Named Section Colors & Early Alert preference
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/settings/preferences`).set(validPreferencesPayload(created))
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/settings/preferences`).update({
      collegeColorName: "sunset orange",
      vacationColorName: "turquoise",
      earlyAlertEnabled: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/settings/preferences`).update({
      earlyAlertEnabled: "ten_minutes",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bobDb.doc(`users/${ALICE_UID}/settings/preferences`).update({
      collegeColorName: "black",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("AI Chat Sessions & Messages enforce Parent Gate, append-only messages, and isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Orphaned message without parent session must fail
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/ai_sessions/missing_session/messages/msg_1`).set({
      role: "user",
      text: "Change college color to teal",
      appliedActions: "",
      createdAt: created,
    })
  );

  // Create session then message succeeds
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/ai_sessions/sess_1`).set({
      title: "Customize College Theme",
      lastMessagePreview: "Change college color to teal",
      messageCount: 1,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/ai_sessions/sess_1/messages/msg_1`).set({
      role: "user",
      text: "Change college color to teal",
      appliedActions: "",
      createdAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/ai_sessions/sess_1/messages/msg_2`).set({
      role: "model",
      text: "Updated College section color to Teal!",
      appliedActions: "Set College color -> Teal",
      createdAt: new Date(Date.now() - 1000),
    })
  );

  // Messages are immutable (update denied)
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/ai_sessions/sess_1/messages/msg_1`).update({
      text: "Tampered history",
    })
  );

  // Invalid role rejected
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/ai_sessions/sess_1/messages/msg_3`).set({
      role: "system",
      text: "Injected",
      appliedActions: "",
      createdAt: created,
    })
  );

  // Cross-user isolation
  await assertFails(
    bobDb.collection(`users/${ALICE_UID}/ai_sessions/sess_1/messages`).get()
  );
});
