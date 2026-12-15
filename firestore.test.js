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
const CHARLIE_UID = "charlie_uid_303";
const ADMIN_EMAIL = "english775128519@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msOffset = 5000) {
  return new Date(Date.now() - msOffset);
}

function futureDate(msOffset = 120000) {
  return new Date(Date.now() + msOffset);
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

test("Unauthenticated users are denied on all collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("families").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("invitations").doc("JTH_INV_01").get());
  await assertFails(unauth.collection("notifications").get());
  await assertFails(unauth.collection("support_requests").get());
});

test("User profile and private PII isolation + shadow update prevention", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "سالم العتيبي",
      preferredLanguage: "ar",
      themeMode: "system",
      subscriptionTier: "FREE",
      notificationsEnabled: true,
      eventRemindersEnabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Private PII doc
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("private").doc("info").set({
      userId: ALICE_UID,
      email: "salem@example.com",
      phone: "+966500000001",
      country: "SA",
      privacyHideBirthDates: false,
      privacyHideLocations: false,
      privacyProtectChildren: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob cannot read Alice's profile or private PII
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("private").doc("info").get());

  // Shadow update with ghost field must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Salem",
      isAdmin: true,
      updatedAt: pastDate(1000),
    })
  );

  // Future timestamp must fail
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      preferredLanguage: "en",
      themeMode: "light",
      subscriptionTier: "FREE",
      notificationsEnabled: true,
      eventRemindersEnabled: true,
      createdAt: futureDate(),
      updatedAt: futureDate(),
    })
  );
});

test("Family tree, members, relationships, memories, events, and filtered queries", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(10000);
  const familyId = "fam_alrasheed_01";

  await assertSucceeds(
    aliceDb.collection("families").doc(familyId).set({
      ownerId: ALICE_UID,
      familyName: "آل رشيد",
      treeTitle: "شجرة عائلة آل رشيد",
      treeType: "PATERNAL",
      description: "تاريخ العائلة عبر الأجيال",
      motto: "جذور راسخة ومستقبل واعد",
      oldestAncestorName: "الجد رشيد الكبير",
      privacyLevel: "PRIVATE",
      memberUids: [ALICE_UID],
      adminUids: [ALICE_UID],
      editorUids: [ALICE_UID],
      rolesMap: { [ALICE_UID]: "OWNER" },
      createdAt: now,
      updatedAt: now,
    })
  );

  // Filtered query succeeds; unfiltered query fails
  await assertSucceeds(
    aliceDb.collection("families").where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(aliceDb.collection("families").get());
  await assertFails(bobDb.collection("families").where("memberUids", "array-contains", ALICE_UID).get());

  // Add family member (NO @DocumentId `id` field)
  await assertSucceeds(
    aliceDb.collection("families").doc(familyId).collection("members").doc("mem_1").set({
      familyId,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      editorUids: [ALICE_UID],
      fullName: "رشيد بن عبدالله",
      gender: "MALE",
      birthYear: 1920,
      birthPlace: "الرياض",
      deceased: true,
      childProtected: false,
      hideBirthDate: false,
      hideLocation: false,
      generationHint: 0,
      createdBy: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject document with explicit `id` field
  await assertFails(
    aliceDb.collection("families").doc(familyId).collection("members").doc("mem_bad").set({
      id: "mem_bad",
      familyId,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      editorUids: [ALICE_UID],
      fullName: "Test",
      gender: "MALE",
      deceased: false,
      childProtected: false,
      hideBirthDate: false,
      hideLocation: false,
      generationHint: 1,
      createdBy: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Add second member and relationship
  await assertSucceeds(
    aliceDb.collection("families").doc(familyId).collection("members").doc("mem_2").set({
      familyId,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      editorUids: [ALICE_UID],
      fullName: "خالد بن رشيد",
      fatherName: "رشيد بن عبدالله",
      gender: "MALE",
      birthYear: 1952,
      deceased: false,
      childProtected: false,
      hideBirthDate: false,
      hideLocation: false,
      generationHint: 1,
      createdBy: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("families").doc(familyId).collection("relationships").doc("rel_1").set({
      familyId,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      editorUids: [ALICE_UID],
      sourceMemberId: "mem_1",
      targetMemberId: "mem_2",
      relationshipType: "PARENT_CHILD",
      createdBy: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Memory & Event & Activity Log
  await assertSucceeds(
    aliceDb.collection("families").doc(familyId).collection("memories").doc("memory_1").set({
      familyId,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      editorUids: [ALICE_UID],
      title: "البيت القديم",
      description: "صورة وذكرى للبيت التراثي",
      category: "FAMILY_STORY",
      mediaType: "TEXT",
      visibility: "FAMILY",
      relatedMemberIds: ["mem_1"],
      createdBy: ALICE_UID,
      createdByName: "سالم",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("families").doc(familyId).collection("events").doc("event_1").set({
      familyId,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      editorUids: [ALICE_UID],
      title: "اللقاء السنوي للعائلة",
      eventType: "REUNION",
      eventDate: "2026-12-25",
      relatedMemberIds: ["mem_2"],
      reminderEnabled: true,
      createdBy: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("families").doc(familyId).collection("activity_logs").doc("log_1").set({
      familyId,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      actorId: ALICE_UID,
      actorName: "سالم",
      action: "CREATE_TREE",
      details: "تم إنشاء شجرة العائلة",
      createdAt: now,
    })
  );

  // Activity logs are immutable
  await assertFails(
    aliceDb.collection("families").doc(familyId).collection("activity_logs").doc("log_1").delete()
  );

  // Subcollection filtered queries succeed
  await assertSucceeds(
    aliceDb.collection("families").doc(familyId).collection("members").where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertSucceeds(
    aliceDb.collection("families").doc(familyId).collection("relationships").where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(
    bobDb.collection("families").doc(familyId).collection("members").where("memberUids", "array-contains", ALICE_UID).get()
  );
});

test("Invitation acceptance and Viewer role enforcement", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = pastDate(10000);
  const familyId = "fam_shared_01";
  const inviteCode = "JTH_INV_9988";

  await assertSucceeds(
    aliceDb.collection("families").doc(familyId).set({
      ownerId: ALICE_UID,
      familyName: "Al-Mansoor",
      treeTitle: "Al-Mansoor Heritage",
      treeType: "EXTENDED",
      privacyLevel: "PRIVATE",
      memberUids: [ALICE_UID],
      adminUids: [ALICE_UID],
      editorUids: [ALICE_UID],
      rolesMap: { [ALICE_UID]: "OWNER" },
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("invitations").doc(inviteCode).set({
      familyId,
      familyName: "Al-Mansoor",
      ownerId: ALICE_UID,
      inviterId: ALICE_UID,
      inviterName: "Alice",
      invitationCode: inviteCode,
      assignedRole: "VIEWER",
      status: "PENDING",
      expiresAtMillis: Date.now() + 86400000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Charlie cannot list Alice's invitations
  await assertFails(charlieDb.collection("invitations").get());

  // Bob looks up the invitation by code and accepts it
  await assertSucceeds(bobDb.collection("invitations").doc(inviteCode).get());
  await assertSucceeds(
    bobDb.collection("invitations").doc(inviteCode).update({
      status: "ACCEPTED",
      acceptedByUid: BOB_UID,
      updatedAt: pastDate(1000),
    })
  );

  // Cannot re-accept or reopen an accepted invitation
  await assertFails(
    charlieDb.collection("invitations").doc(inviteCode).update({
      status: "ACCEPTED",
      acceptedByUid: CHARLIE_UID,
      updatedAt: pastDate(500),
    })
  );

  // Bob joins the family doc as VIEWER using accepted invite
  await assertSucceeds(
    bobDb.collection("families").doc(familyId).update({
      memberUids: [ALICE_UID, BOB_UID],
      rolesMap: { [ALICE_UID]: "OWNER", [BOB_UID]: "VIEWER" },
      pendingInviteCode: inviteCode,
      updatedAt: pastDate(500),
    })
  );

  // Bob can now read the family doc, but cannot write members because he is not in editorUids
  await assertSucceeds(bobDb.collection("families").doc(familyId).get());
  await assertFails(
    bobDb.collection("families").doc(familyId).collection("members").doc("mem_x").set({
      familyId,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      editorUids: [ALICE_UID],
      fullName: "Unauthorized Member",
      gender: "MALE",
      deceased: false,
      childProtected: false,
      hideBirthDate: false,
      hideLocation: false,
      generationHint: 1,
      createdBy: BOB_UID,
      createdAt: pastDate(100),
      updatedAt: pastDate(100),
    })
  );
});

test("Email spoofing test on support_requests admin updates", async () => {
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const spoofAdminDb = testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();
  const realAdminDb = testEnv.authenticatedContext("real_admin_uid", {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();

  const now = pastDate(5000);
  await assertSucceeds(
    bobDb.collection("support_requests").doc("req_1").set({
      userId: BOB_UID,
      userEmail: "bob@example.com",
      subject: "Need help exporting PDF",
      message: "How do I export a multi-page poster?",
      status: "OPEN",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Spoofed unverified admin email must be rejected
  await assertFails(
    spoofAdminDb.collection("support_requests").doc("req_1").update({
      status: "RESOLVED",
      updatedAt: pastDate(1000),
    })
  );

  // Verified admin succeeds
  await assertSucceeds(
    realAdminDb.collection("support_requests").doc("req_1").update({
      status: "RESOLVED",
      updatedAt: pastDate(1000),
    })
  );
});
