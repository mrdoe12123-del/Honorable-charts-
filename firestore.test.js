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
const CHARLIE_UID = "charlie_789";
const CHAT_ID = `${ALICE_UID}_${BOB_UID}`;

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules, host: emulatorHost, port: emulatorPort },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Global dashboard, user chatting names, private chats, and statuses enforce proper rules", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "ChiefAlice",
      about: "Hey there! I am using Honorables Charts.",
      shareCode: "ALICE1",
      avatarColorIndex: 0,
      chatNameChosen: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Dashboard messages visible to all signed-in users, blocked when signed out
  await assertSucceeds(
    aliceDb.collection("dashboard_messages").doc("d1").set({
      senderId: ALICE_UID,
      senderName: "ChiefAlice",
      senderColor: 0,
      text: "Hello everyone on the dashboard!",
      reactions: [],
      createdAt: ts,
    })
  );
  await assertSucceeds(bobDb.collection("dashboard_messages").get());
  await assertFails(unauthDb.collection("dashboard_messages").get());

  // Anyone signed in can react to a dashboard message, only sender can delete
  await assertSucceeds(
    bobDb.collection("dashboard_messages").doc("d1").update({
      reactions: [`${BOB_UID}:❤️`],
    })
  );
  await assertFails(bobDb.collection("dashboard_messages").doc("d1").delete());
  await assertSucceeds(aliceDb.collection("dashboard_messages").doc("d1").delete());

  // Voice message on Global Dashboard works for signed-in user & reacts cleanly
  await assertSucceeds(
    aliceDb.collection("dashboard_messages").doc("v1").set({
      senderId: ALICE_UID,
      senderName: "ChiefAlice",
      senderColor: 0,
      text: "Voice message (0:06)",
      reactions: [],
      messageType: "VOICE",
      audioBase64: "AAAAIGZ0eXBpc29tAAACAGlzb21pc28yYXZjMW1wNDE=",
      audioDurationSec: 6,
      audioWaveform: [20, 45, 70, 50, 30],
      createdAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection("dashboard_messages").doc("v_bad").set({
      senderId: ALICE_UID,
      senderName: "ChiefAlice",
      senderColor: 0,
      text: "Voice message (0:06)",
      reactions: [],
      messageType: "VOICE",
      audioBase64: "too_short",
      audioDurationSec: 0,
      createdAt: ts,
    })
  );

  // Private chats remain strictly isolated to participants
  await assertSucceeds(
    aliceDb.collection("chats").doc(CHAT_ID).set({
      userAId: ALICE_UID,
      userAName: "ChiefAlice",
      userAColor: 0,
      userBId: BOB_UID,
      userBName: "Bob",
      userBColor: 1,
      participantUids: [ALICE_UID, BOB_UID],
      lastMessagePreview: "",
      lastSenderId: "",
      userAUnread: 0,
      userBUnread: 0,
      userATyping: false,
      userBTyping: false,
      userAReadAt: ts,
      userBReadAt: ts,
      userAActiveAt: ts,
      userBActiveAt: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("chats").doc(CHAT_ID).collection("messages").doc("m_voice").set({
      senderId: BOB_UID,
      senderName: "Bob",
      text: "Voice message (0:04)",
      participantUids: [ALICE_UID, BOB_UID],
      reactions: [],
      messageType: "VOICE",
      audioBase64: "AAAAIGZ0eXBpc29tAAACAGlzb21pc28yYXZjMW1wNDE=",
      audioDurationSec: 4,
      audioWaveform: [25, 60, 80, 40],
      createdAt: ts,
    })
  );
  await assertFails(charlieDb.collection("chats").doc(CHAT_ID).get());
});

test("Dashboard group video/voice calls allow 16+ participants to join, update media state, and exchange scoped signals", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = new Date(Date.now() - 1000);
  const callRef = "global_room";

  // Start a video call with maxParticipants = 50 (>15 people supported)
  await assertSucceeds(
    aliceDb.collection("dashboard_calls").doc(callRef).set({
      callId: callRef,
      callType: "VIDEO",
      status: "ACTIVE",
      hostId: ALICE_UID,
      hostName: "ChiefAlice",
      maxParticipants: 50,
      activeParticipantIds: [ALICE_UID],
      startedAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(unauthDb.collection("dashboard_calls").doc(callRef).get());

  // Any signed-in user can see the ongoing call and join with 18+ participants
  const eighteenUsers = Array.from({ length: 18 }, (_, i) => `user_${i}`);
  await assertSucceeds(bobDb.collection("dashboard_calls").doc(callRef).get());
  await assertSucceeds(
    bobDb.collection("dashboard_calls").doc(callRef).update({
      activeParticipantIds: [ALICE_UID, BOB_UID, ...eighteenUsers],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Participant document creation & self-update works; cross-user tamper rejected
  await assertSucceeds(
    bobDb.collection("dashboard_calls").doc(callRef).collection("participants").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      avatarColorIndex: 1,
      videoEnabled: true,
      micMuted: false,
      joinedAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    charlieDb.collection("dashboard_calls").doc(callRef).collection("participants").doc(BOB_UID).update({
      micMuted: true,
      updatedAt: ts,
    })
  );

  // WebRTC signals scoped strictly to fromUid / toUid
  await assertSucceeds(
    aliceDb.collection("dashboard_calls").doc(callRef).collection("signals").doc("sig1").set({
      fromUid: ALICE_UID,
      toUid: BOB_UID,
      signalType: "OFFER",
      payload: "v=0...",
      callSessionTs: 123456,
      createdAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("dashboard_calls").doc(callRef).collection("signals").where("toUid", "==", BOB_UID).get()
  );
  await assertFails(
    charlieDb.collection("dashboard_calls").doc(callRef).collection("signals").where("toUid", "==", BOB_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("dashboard_calls").doc(callRef).collection("signals").doc("sig1").delete()
  );
});

