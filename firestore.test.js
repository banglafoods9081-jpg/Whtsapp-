const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";
const CHARLIE_UID = "charlie_uid_789";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 2000) {
  return new Date(Date.now() - offsetMs);
}

function futureDate(offsetMs = 86400000) {
  return new Date(Date.now() + offsetMs);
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

// 1. Users & Private PII Isolation
test("Users: unauthenticated denied; owner create/update works; PII private subcollection isolated", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(5000);

  await assertFails(unauthDb.collection("users").limit(10).get());

  // Valid Kotlin-aligned user profile create (no @DocumentId `id` key)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      displayName: "Alice Rivera",
      username: "alice_r",
      about: "Hey there! Using ZAPP.",
      avatarColorHex: "#00A86B",
      online: true,
      lastSeen: now,
      privacyLastSeen: "everyone",
      privacyPhoto: "everyone",
      privacyStatus: "everyone",
      readReceipts: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject ghost field or @DocumentId id field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isVerified: true,
      updatedAt: pastDate(1000),
    })
  );

  // Reject cross-user write
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hacked",
      updatedAt: pastDate(1000),
    })
  );

  // Bounded directory query succeeds; unbounded fails
  await assertSucceeds(aliceDb.collection("users").limit(50).get());
  await assertFails(aliceDb.collection("users").get());

  // Private PII isolation
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("private").doc("prefs").set({
      uid: ALICE_UID,
      email: "alice@example.com",
      phoneNumber: "+15551234567",
      themeMode: "dark",
      pushMessages: true,
      pushGroups: true,
      pushCalls: true,
      pushStatus: true,
      enterToSend: true,
      mediaAutoDownload: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("private").doc("prefs").get()
  );
});

// 2. Chats & Messages
test("Chats and Messages: participant isolation, message edit/react, and query alignment", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = pastDate(5000);
  const chatId = `dm_${ALICE_UID}_${BOB_UID}`;

  // Participant can check non-existent DM doc before creating; Charlie cannot probe it
  await assertSucceeds(aliceDb.collection("chats").doc(chatId).get());
  await assertFails(charlieDb.collection("chats").doc(chatId).get());

  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).set({
      chatType: "direct",
      title: "Bob",
      participantUids: [ALICE_UID, BOB_UID],
      lastMessageText: "",
      lastMessageSenderId: ALICE_UID,
      lastMessageType: "text",
      lastMessageAt: now,
      pinnedBy: [],
      archivedBy: [],
      mutedBy: [],
      typingUids: [],
      unreadCounts: {},
      createdBy: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Non-participant Charlie cannot read or list
  await assertFails(charlieDb.collection("chats").doc(chatId).get());
  await assertFails(charlieDb.collection("chats").get());

  // Participant filtered list query succeeds
  await assertSucceeds(
    bobDb.collection("chats").where("participantUids", "array-contains", BOB_UID).get()
  );

  // Alice sends message
  const msgId = "msg_1";
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc(msgId).set({
      chatId,
      senderId: ALICE_UID,
      senderName: "Alice",
      participantUids: [ALICE_UID, BOB_UID],
      text: "Hello Bob!",
      messageType: "text",
      forwarded: false,
      edited: false,
      deletedForEveryone: false,
      reactions: {},
      deliveredTo: [ALICE_UID],
      readBy: [ALICE_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Charlie cannot read existing message, run unfiltered list, or inject a message into chat
  await assertFails(
    charlieDb.collection("chats").doc(chatId).collection("messages").doc(msgId).get()
  );
  await assertFails(
    charlieDb.collection("chats").doc(chatId).collection("messages").get()
  );
  await assertFails(
    charlieDb.collection("chats").doc(chatId).collection("messages").doc("msg_spoof").set({
      chatId,
      senderId: CHARLIE_UID,
      senderName: "Charlie",
      participantUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      text: "Spoof",
      messageType: "text",
      forwarded: false,
      edited: false,
      deletedForEveryone: false,
      reactions: {},
      deliveredTo: [CHARLIE_UID],
      readBy: [CHARLIE_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob can react and mark read, but cannot edit Alice's text
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages").doc(msgId).update({
      reactions: { [BOB_UID]: "👍" },
      readBy: [ALICE_UID, BOB_UID],
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    bobDb.collection("chats").doc(chatId).collection("messages").doc(msgId).update({
      text: "Tampered",
      edited: true,
      updatedAt: pastDate(1000),
    })
  );

  // Alice can edit her own message
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc(msgId).update({
      text: "Hello Bob! (edited)",
      edited: true,
      updatedAt: pastDate(500),
    })
  );
});

// 3. Groups, GroupInvites & GroupMembers
test("Groups: admin vs member permissions, invite join, and leave", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = pastDate(5000);
  const groupId = "group_1";
  const chatId = "chat_group_1";
  const inviteCode = "ZAPP9988";

  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).set({
      chatType: "group",
      title: "ZAPP Builders",
      groupId,
      participantUids: [ALICE_UID],
      lastMessageText: "Group created",
      lastMessageSenderId: ALICE_UID,
      lastMessageType: "text",
      lastMessageAt: now,
      pinnedBy: [],
      archivedBy: [],
      mutedBy: [],
      typingUids: [],
      unreadCounts: {},
      createdBy: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("groups").doc(groupId).set({
      name: "ZAPP Builders",
      description: "Android engineering",
      chatId,
      ownerId: ALICE_UID,
      adminUids: [ALICE_UID],
      memberUids: [ALICE_UID],
      inviteCode,
      announcementsOnly: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("groupInvites").doc(inviteCode).set({
      groupId,
      groupName: "ZAPP Builders",
      chatId,
      ownerId: ALICE_UID,
      createdAt: now,
    })
  );

  // Non-member cannot list groups without filter, nor get unjoined group
  await assertFails(charlieDb.collection("groups").doc(groupId).get());

  // Bob looks up invite and joins group + chat
  await assertSucceeds(bobDb.collection("groupInvites").doc(inviteCode).get());
  await assertSucceeds(
    bobDb.collection("groups").doc(groupId).update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).update({
      participantUids: [ALICE_UID, BOB_UID],
      updatedAt: pastDate(1000),
    })
  );

  // Bob (regular member) cannot rename group; Alice (admin) can
  await assertFails(
    bobDb.collection("groups").doc(groupId).update({
      name: "Hijacked",
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    aliceDb.collection("groups").doc(groupId).update({
      name: "ZAPP Core Team",
      updatedAt: pastDate(500),
    })
  );
});

// 4. Statuses & Calls & Safety
test("Statuses, Calls (terminal lock), Blocks, and Reports enforce strict invariants", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(5000);

  // Status create & viewCount increment
  await assertSucceeds(
    aliceDb.collection("statuses").doc("status_1").set({
      userId: ALICE_UID,
      authorName: "Alice",
      statusType: "text",
      text: "Shipping ZAPP today!",
      backgroundColorHex: "#00A86B",
      audience: "everyone",
      allowedViewerUids: [],
      viewCount: 0,
      expiresAt: futureDate(86400000),
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("statusViews").doc(`status_1_${BOB_UID}`).get()
  );
  await assertFails(
    bobDb.collection("statusViews").doc(`status_1_${ALICE_UID}`).get()
  );
  await assertSucceeds(
    bobDb.collection("statuses").doc("status_1").update({
      viewCount: 1,
      updatedAt: pastDate(1000),
    })
  );

  // Call create -> accepted -> ended -> terminal lock blocks subsequent edits
  const callId = "call_1";
  await assertSucceeds(
    aliceDb.collection("calls").doc(callId).set({
      callerId: ALICE_UID,
      callerName: "Alice",
      calleeId: BOB_UID,
      calleeName: "Bob",
      participantUids: [ALICE_UID, BOB_UID],
      callType: "video",
      status: "ringing",
      offerSdp: "v=0\no=- 1 1 IN IP4 127.0.0.1",
      durationSeconds: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("calls").doc(callId).update({
      status: "ended",
      durationSeconds: 42,
      updatedAt: pastDate(500),
    })
  );

  // Terminal state locked: further updates must fail
  await assertFails(
    aliceDb.collection("calls").doc(callId).update({
      status: "accepted",
      updatedAt: pastDate(200),
    })
  );

  // Tampered future createdAt must fail
  await assertFails(
    aliceDb.collection("reports").doc("rep_1").set({
      reporterId: ALICE_UID,
      targetType: "user",
      targetId: BOB_UID,
      reason: "Spam",
      details: "Test",
      createdAt: futureDate(60000),
    })
  );

  // UserBlock owner isolation
  await assertSucceeds(
    aliceDb.collection("userBlocks").doc(`${ALICE_UID}_${BOB_UID}`).set({
      blockerId: ALICE_UID,
      blockedUserId: BOB_UID,
      blockedName: "Bob",
      createdAt: now,
    })
  );
  await assertFails(
    bobDb.collection("userBlocks").doc(`${ALICE_UID}_${BOB_UID}`).delete()
  );
});
