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

test("Unauthenticated access is denied across user collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("conversations").get());
});

test("User profile create, partial update, and role-escalation rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      role: "USER",
      preferredLanguage: "EN",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid partial update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice NOVA",
      preferredLanguage: "MS",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject self-escalation to ADMIN
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "ADMIN",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject cross-user read
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
});

test("Conversations and messages CRUD, partial update, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1").set({
      userId: ALICE_UID,
      title: "First chat",
      activeModelId: "gemini-3.8-flash",
      lastMessagePreview: "Hello",
      pinned: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1")
      .collection("messages").doc("msg_1").set({
        userId: ALICE_UID,
        conversationId: "conv_1",
        role: "USER",
        content: "Hello NOVA",
        modelId: "gemini-3.8-flash",
        providerName: "Google Gemini",
        routingReason: "Quick conversation",
        status: "COMPLETE",
        attachmentIdsCsv: "",
        edited: false,
        createdAt: now,
        updatedAt: now,
      })
  );

  // Valid edit message update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1")
      .collection("messages").doc("msg_1").update({
        content: "Hello NOVA updated",
        edited: true,
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // List own conversations succeeds; Bob cannot read/list Alice's
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("conversations").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1").collection("messages").get()
  );

  // Reject ghost field / @DocumentId id injection on create
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_2").set({
      id: "conv_2",
      userId: ALICE_UID,
      title: "Ghost ID",
      activeModelId: "gemini-3.8-flash",
      lastMessagePreview: "",
      pinned: false,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Providers and usage records enforce ownership and bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("providers").doc("prov_1").set({
      userId: ALICE_UID,
      name: "My OpenAI",
      format: "OPENAI_COMPATIBLE",
      endpointUrl: "https://api.openai.com/v1",
      hasApiKey: true,
      apiKeyMask: "sk-1••••abcd",
      enabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("usageRecords").doc("rec_1").set({
      userId: ALICE_UID,
      providerName: "Google Gemini",
      modelId: "gemini-3.8-flash",
      taskType: "VISION",
      promptChars: 42,
      responseChars: 120,
      latencyMs: 950,
      succeeded: true,
      errorMessage: "",
      createdAt: now,
    })
  );

  // Future timestamp tampered rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("usageRecords").doc("rec_2").set({
      userId: ALICE_UID,
      providerName: "Google Gemini",
      modelId: "gemini-3.8-flash",
      taskType: "CHAT",
      promptChars: 10,
      responseChars: 10,
      latencyMs: 100,
      succeeded: true,
      errorMessage: "",
      createdAt: new Date(Date.now() + 60000),
    })
  );
});
