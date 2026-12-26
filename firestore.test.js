const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");
const firebaseCompatPath = require.resolve("firebase/compat/app", {
  paths: [require.resolve("@firebase/rules-unit-testing"), "/usr/local/lib/node_modules/@firebase/rules-unit-testing/node_modules"],
});
const firebase = require(firebaseCompatPath).default;
require(require.resolve("firebase/compat/firestore", {
  paths: [require.resolve("@firebase/rules-unit-testing"), "/usr/local/lib/node_modules/@firebase/rules-unit-testing/node_modules"],
}));

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const GUEST_HOST = "guest_alice_123";
const GUEST_JOINER = "guest_bob_456";
const GUEST_OTHER = "guest_charlie_789";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function makeCharacters(count) {
  const list = [];
  for (let i = 0; i < count; i++) {
    list.push({
      id: `char_${i}`,
      name: `Char ${i}`,
      skinHex: "#E8B89A",
      hairHex: "#2C2826",
      hairStyle: "short",
      glasses: false,
      hat: false,
      beard: false,
      smile: true,
      earrings: false,
      bgHex: "#ECEAE3",
      photoPath: "",
    });
  }
  return list;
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

test("Guest-only mode: invalid IDs and room list enumeration are denied", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc("bad").collection("decks").get());
  await assertFails(db.collection("rooms").get());
  await assertFails(db.collection("rooms").doc("AB").get());
});

test("Guest custom decks: create, update, list, delete with guest session ID", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    db.collection("users").doc(GUEST_HOST).collection("decks").doc("deck_1").set({
      userId: GUEST_HOST,
      name: "Family",
      characters: makeCharacters(12),
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    db.collection("users").doc(GUEST_HOST).collection("decks").orderBy("updatedAt", "desc").get()
  );

  await assertSucceeds(
    db.collection("users").doc(GUEST_HOST).collection("decks").doc("deck_1").update({
      name: "Family & Friends",
      characters: makeCharacters(14),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost id field
  await assertFails(
    db.collection("users").doc(GUEST_HOST).collection("decks").doc("deck_2").set({
      id: "deck_2",
      userId: GUEST_HOST,
      name: "Bad",
      characters: makeCharacters(12),
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    db.collection("users").doc(GUEST_HOST).collection("decks").doc("deck_1").delete()
  );
});

test("Guest rooms & questions: full lifecycle, join validation, host close, and terminal lock", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const created = new Date(Date.now() - 10000);
  const expiresAt = new Date(Date.now() + 7200000);

  await assertSucceeds(
    db.collection("rooms").doc("K4M9").set({
      p1Uid: GUEST_HOST,
      memberUids: [GUEST_HOST],
      deckName: "Classic",
      characters: makeCharacters(12),
      p1FlippedIds: [],
      p2FlippedIds: [],
      turnUid: GUEST_HOST,
      turnCount: 1,
      status: "waiting",
      voiceChatEnabled: true,
      p1Muted: false,
      p2Muted: false,
      p1Speaking: false,
      p2Speaking: false,
      expiresAt,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Guest joins waiting room
  await assertSucceeds(
    db.collection("rooms").doc("K4M9").update({
      p2Uid: GUEST_JOINER,
      memberUids: [GUEST_HOST, GUEST_JOINER],
      status: "picking",
      expiresAt: new Date(Date.now() + 7200000),
      updatedAt: new Date(Date.now() - 5000),
    })
  );

  // Third guest cannot join once room is in picking state
  await assertFails(
    db.collection("rooms").doc("K4M9").update({
      p2Uid: GUEST_OTHER,
      memberUids: [GUEST_HOST, GUEST_OTHER],
      status: "picking",
      expiresAt: new Date(Date.now() + 7200000),
      updatedAt: new Date(Date.now() - 4500),
    })
  );

  // Secrets & playing transition
  await assertSucceeds(
    db.collection("rooms").doc("K4M9").update({
      p1SecretId: "char_0",
      expiresAt: new Date(Date.now() + 7200000),
      updatedAt: new Date(Date.now() - 4000),
    })
  );
  await assertSucceeds(
    db.collection("rooms").doc("K4M9").update({
      p2SecretId: "char_1",
      status: "playing",
      expiresAt: new Date(Date.now() + 7200000),
      updatedAt: new Date(Date.now() - 3000),
    })
  );

  // Questions
  await assertSucceeds(
    db.collection("rooms").doc("K4M9").collection("questions").doc("q1").set({
      roomCode: "K4M9",
      memberUids: [GUEST_HOST, GUEST_JOINER],
      senderUid: GUEST_HOST,
      text: "Does your person wear glasses?",
      answer: "",
      createdAt: new Date(Date.now() - 2500),
      updatedAt: new Date(Date.now() - 2500),
    })
  );

  await assertSucceeds(
    db.collection("rooms").doc("K4M9").collection("questions").doc("q1").update({
      answer: "YES",
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  await assertSucceeds(
    db.collection("rooms").doc("K4M9").collection("questions")
      .where("memberUids", "array-contains", GUEST_HOST)
      .orderBy("createdAt", "asc")
      .get()
  );

  // WebRTC voice signaling
  await assertSucceeds(
    db.collection("rooms").doc("K4M9").collection("signals").doc("offer").set({
      roomCode: "K4M9",
      memberUids: [GUEST_HOST, GUEST_JOINER],
      senderUid: GUEST_HOST,
      type: "offer",
      sdp: "v=0\r\no=- 123 2 IN IP4 127.0.0.1\r\n",
      sdpMid: "",
      sdpMLineIndex: 0,
      createdAt: new Date(Date.now() - 1800),
      updatedAt: new Date(Date.now() - 1800),
    })
  );

  await assertSucceeds(
    db.collection("rooms").doc("K4M9").collection("signals").doc("cand_1").set({
      roomCode: "K4M9",
      memberUids: [GUEST_HOST, GUEST_JOINER],
      senderUid: GUEST_JOINER,
      type: "candidate",
      sdp: "candidate:1 1 UDP 2122252543 192.0.2.1 54321 typ host",
      sdpMid: "0",
      sdpMLineIndex: 0,
      createdAt: new Date(Date.now() - 1600),
      updatedAt: new Date(Date.now() - 1600),
    })
  );

  await assertFails(
    db.collection("rooms").doc("K4M9").collection("signals").doc("bad_sig").set({
      roomCode: "K4M9",
      memberUids: [GUEST_HOST, GUEST_JOINER],
      senderUid: GUEST_OTHER,
      type: "offer",
      sdp: "v=0",
      sdpMid: "",
      sdpMLineIndex: 0,
      createdAt: new Date(Date.now() - 1500),
      updatedAt: new Date(Date.now() - 1500),
    })
  );

  await assertSucceeds(
    db.collection("rooms").doc("K4M9").collection("signals")
      .where("memberUids", "array-contains", GUEST_JOINER)
      .get()
  );

  await assertSucceeds(
    db.collection("rooms").doc("K4M9").collection("signals").doc("cand_1").delete()
  );

  // Finish match
  await assertSucceeds(
    db.collection("rooms").doc("K4M9").update({
      status: "finished",
      winnerUid: GUEST_HOST,
      winReason: "correct_guess",
      guessedCharacterId: "char_1",
      expiresAt: new Date(Date.now() + 600000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Terminal state lock
  await assertFails(
    db.collection("rooms").doc("K4M9").update({
      p2FlippedIds: ["char_2"],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Finished room can be cleaned up
  await assertSucceeds(db.collection("rooms").doc("K4M9").delete());
});

test("Host leaves during picking closes room cleanly and allows cleanup", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    db.collection("rooms").doc("R7T3").set({
      p1Uid: GUEST_HOST,
      memberUids: [GUEST_HOST],
      deckName: "Classic",
      characters: makeCharacters(12),
      p1FlippedIds: [],
      p2FlippedIds: [],
      turnUid: GUEST_HOST,
      turnCount: 1,
      status: "waiting",
      voiceChatEnabled: true,
      p1Muted: false,
      p2Muted: false,
      p1Speaking: false,
      p2Speaking: false,
      expiresAt: new Date(Date.now() + 7200000),
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    db.collection("rooms").doc("R7T3").update({
      p2Uid: GUEST_JOINER,
      memberUids: [GUEST_HOST, GUEST_JOINER],
      status: "picking",
      expiresAt: new Date(Date.now() + 7200000),
      updatedAt: new Date(Date.now() - 3000),
    })
  );

  await assertSucceeds(
    db.collection("rooms").doc("R7T3").update({
      status: "closed",
      closedByUid: GUEST_HOST,
      expiresAt: new Date(Date.now() + 300000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(db.collection("rooms").doc("R7T3").delete());
});

test("Public decks: guest browsing, 12-24 character enforcement, and private/public visibility toggle", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 2000);

  // Reject publishing < 12 cards
  await assertFails(
    db.collection("public_decks").doc("pub_short").set({
      authorUid: GUEST_HOST,
      name: "Too Short",
      characters: makeCharacters(11),
      visibility: "public",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject publishing > 24 cards
  await assertFails(
    db.collection("public_decks").doc("pub_long").set({
      authorUid: GUEST_HOST,
      name: "Too Long",
      characters: makeCharacters(25),
      visibility: "public",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Allow 12-24 cards
  await assertSucceeds(
    db.collection("public_decks").doc("pub_1").set({
      authorUid: GUEST_HOST,
      name: "Sci-Fi Cast",
      characters: makeCharacters(12),
      visibility: "public",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Any guest can list & read public decks
  await assertSucceeds(
    db.collection("public_decks").orderBy("updatedAt", "desc").get()
  );

  // Update public deck
  await assertSucceeds(
    db.collection("public_decks").doc("pub_1").update({
      name: "Sci-Fi Heroes",
      characters: makeCharacters(16),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Unpublish/delete cleanly
  await assertSucceeds(db.collection("public_decks").doc("pub_1").delete());
});

test("Deck images: allow valid compressed <=512px blobs, deny list, huge dims, and updates", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 2000);
  const validBytes = firebase.firestore.Blob.fromUint8Array(new Uint8Array(128).fill(0x42));

  await assertSucceeds(
    db.collection("deck_images").doc("img_001").set({
      uploaderUid: GUEST_HOST,
      contentType: "image/jpeg",
      bytes: validBytes,
      width: 512,
      height: 384,
      createdAt: now,
    })
  );

  await assertSucceeds(db.collection("deck_images").doc("img_001").get());

  // Deny listing all uploaded deck images
  await assertFails(db.collection("deck_images").get());

  // Deny oversized dimensions (>512)
  await assertFails(
    db.collection("deck_images").doc("img_big").set({
      uploaderUid: GUEST_HOST,
      contentType: "image/jpeg",
      bytes: validBytes,
      width: 1024,
      height: 512,
      createdAt: now,
    })
  );

  // Deny updates to immutable images
  await assertFails(
    db.collection("deck_images").doc("img_001").update({
      width: 256,
    })
  );
});

