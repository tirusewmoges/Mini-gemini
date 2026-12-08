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

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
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

test("Unauthenticated user cannot read or write conversations or messages", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection(`users/${ALICE_UID}/conversations`).get());
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/conversations`).doc("conv_1").set({
      userId: ALICE_UID,
      title: "Hello",
      mode: "CHAT",
      lastMessagePreview: "Hi",
      messageCount: 1,
      pinned: false,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/conversations/conv_1/messages`).doc("msg_1").set({
      userId: ALICE_UID,
      conversationId: "conv_1",
      role: "user",
      text: "Hello",
      hasImage: false,
      createdAt: past,
    })
  );
});

test("Owner can create, list, partially update, and delete conversations and messages", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  const convRef = aliceDb.collection(`users/${ALICE_UID}/conversations`).doc("conv_1");
  await assertSucceeds(
    convRef.set({
      userId: ALICE_UID,
      title: "Quantum Computing",
      mode: "REASON",
      lastMessagePreview: "Explain qubits",
      messageCount: 0,
      pinned: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // List empty or populated subcollection
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/conversations`).get());

  // Create user message without optional modelUsed
  const msg1Ref = convRef.collection("messages").doc("msg_1");
  await assertSucceeds(
    msg1Ref.set({
      userId: ALICE_UID,
      conversationId: "conv_1",
      role: "user",
      text: "Explain qubits simply.",
      hasImage: false,
      createdAt: created,
    })
  );

  // Create model message with optional modelUsed
  const msg2Ref = convRef.collection("messages").doc("msg_2");
  await assertSucceeds(
    msg2Ref.set({
      userId: ALICE_UID,
      conversationId: "conv_1",
      role: "model",
      text: "A qubit can exist in a superposition of 0 and 1.",
      modelUsed: "gemini-4-hydrogen",
      hasImage: false,
      createdAt: new Date(Date.now() - 1000),
    })
  );

  // List messages
  await assertSucceeds(convRef.collection("messages").orderBy("createdAt", "asc").get());

  // Partial update on conversation (preserves createdAt and userId)
  await assertSucceeds(
    convRef.update({
      title: "Qubit Basics",
      pinned: true,
      messageCount: 2,
      lastMessagePreview: "A qubit can exist in a superposition...",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Messages are immutable on update
  await assertFails(msg1Ref.update({ text: "Tampered" }));

  // Owner can delete message and conversation
  await assertSucceeds(msg1Ref.delete());
  await assertSucceeds(convRef.delete());
});

test("Cross-user access is strictly denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    const past = new Date(Date.now() - 5000);
    await db.collection(`users/${BOB_UID}/conversations`).doc("bob_conv").set({
      userId: BOB_UID,
      title: "Bob Private",
      mode: "CHAT",
      lastMessagePreview: "Secret",
      messageCount: 1,
      pinned: false,
      createdAt: past,
      updatedAt: past,
    });
    await db.collection(`users/${BOB_UID}/conversations/bob_conv/messages`).doc("bob_msg").set({
      userId: BOB_UID,
      conversationId: "bob_conv",
      role: "user",
      text: "My private prompt",
      hasImage: false,
      createdAt: past,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection(`users/${BOB_UID}/conversations`).get());
  await assertFails(aliceDb.collection(`users/${BOB_UID}/conversations`).doc("bob_conv").get());
  await assertFails(aliceDb.collection(`users/${BOB_UID}/conversations`).doc("bob_conv").update({ title: "Hijacked" }));
  await assertFails(aliceDb.collection(`users/${BOB_UID}/conversations`).doc("bob_conv").delete());
  await assertFails(aliceDb.collection(`users/${BOB_UID}/conversations/bob_conv/messages`).get());
});

test("Schema validation rejects ghost fields, invalid enums, future timestamps, and immutable mutations", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);
  const future = new Date(Date.now() + 60000);

  // Reject ghost field / @DocumentId 'id' leakage
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/conversations`).doc("conv_bad_id").set({
      id: "conv_bad_id",
      userId: ALICE_UID,
      title: "Bad",
      mode: "CHAT",
      lastMessagePreview: "",
      messageCount: 0,
      pinned: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Reject invalid mode enum
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/conversations`).doc("conv_bad_mode").set({
      userId: ALICE_UID,
      title: "Bad Mode",
      mode: "ADMIN_HACK",
      lastMessagePreview: "",
      messageCount: 0,
      pinned: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/conversations`).doc("conv_future").set({
      userId: ALICE_UID,
      title: "Future",
      mode: "CHAT",
      lastMessagePreview: "",
      messageCount: 0,
      pinned: false,
      createdAt: future,
      updatedAt: future,
    })
  );

  // Reject immutable createdAt mutation on update
  const validRef = aliceDb.collection(`users/${ALICE_UID}/conversations`).doc("conv_valid");
  await assertSucceeds(
    validRef.set({
      userId: ALICE_UID,
      title: "Valid",
      mode: "CHAT",
      lastMessagePreview: "",
      messageCount: 0,
      pinned: false,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(
    validRef.update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can manage Cloud Files while unauthenticated, cross-user, and malformed writes fail", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  // Unauthenticated access denied
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/files`).get());
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/files`).doc("note_1").set({
      userId: ALICE_UID,
      name: "note.md",
      mimeType: "text/markdown",
      kind: "TEXT",
      sizeBytes: 12,
      preview: "Hello world",
      contentText: "Hello world",
      pinned: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Owner create & list
  const fileRef = aliceDb.collection(`users/${ALICE_UID}/files`).doc("note_1");
  await assertSucceeds(
    fileRef.set({
      userId: ALICE_UID,
      name: "amharic_notes.md",
      mimeType: "text/markdown",
      kind: "TEXT",
      sizeBytes: 42,
      preview: "ሰላም! የኔ ዳመና ፋይል",
      contentText: "ሰላም! የኔ ዳመና ፋይል",
      pinned: false,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/files`).get());

  // Partial rename + pin update succeeds
  await assertSucceeds(
    fileRef.update({
      name: "pinned_amharic_notes.md",
      pinned: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read/update/delete denied
  await assertFails(bobDb.collection(`users/${ALICE_UID}/files`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/files`).doc("note_1").get());
  await assertFails(
    bobDb.collection(`users/${ALICE_UID}/files`).doc("note_1").update({ name: "stolen.md" })
  );
  await assertFails(bobDb.collection(`users/${ALICE_UID}/files`).doc("note_1").delete());

  // Invalid kind or ghost id field rejected
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/files`).doc("bad_kind").set({
      userId: ALICE_UID,
      name: "bad.bin",
      mimeType: "application/octet-stream",
      kind: "EXECUTABLE",
      sizeBytes: 10,
      preview: "bad",
      pinned: false,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/files`).doc("ghost_id").set({
      id: "ghost_id",
      userId: ALICE_UID,
      name: "good.txt",
      mimeType: "text/plain",
      kind: "TEXT",
      sizeBytes: 10,
      preview: "ok",
      pinned: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Owner delete succeeds
  await assertSucceeds(fileRef.delete());
});

