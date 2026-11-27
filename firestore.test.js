const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const BOSS_UID = "boss_uid_123";
const OTHER_UID = "other_uid_456";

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

test("Unauthenticated requests are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(BOSS_UID).get());
  await assertFails(unauthDb.collection("users").doc(BOSS_UID).collection("messages").get());
  await assertFails(unauthDb.collection("users").doc(BOSS_UID).collection("memories").get());
  await assertFails(unauthDb.collection("users").doc(BOSS_UID).collection("tasks").get());
  await assertFails(unauthDb.collection("users").doc(BOSS_UID).collection("reports").get());
  await assertFails(unauthDb.collection("users").doc(BOSS_UID).collection("approvals").get());
});

test("Cross-user isolation: another authenticated user cannot read or write Boss data", async () => {
  const created = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(BOSS_UID).collection("memories").doc("mem_1").set({
      userId: BOSS_UID,
      category: "PREFERENCE",
      title: "Language",
      content: "Respond in English or Roman Urdu",
      createdAt: created,
      updatedAt: created,
    });
  });

  const otherDb = testEnv.authenticatedContext(OTHER_UID).firestore();
  await assertFails(otherDb.collection("users").doc(BOSS_UID).collection("memories").get());
  await assertFails(otherDb.collection("users").doc(BOSS_UID).collection("memories").doc("mem_1").get());
  await assertFails(
    otherDb.collection("users").doc(BOSS_UID).collection("memories").doc("mem_2").set({
      userId: BOSS_UID,
      category: "FACT",
      title: "Spoof",
      content: "Unauthorized",
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("UserSettings create, partial update, and ghost field rejection", async () => {
  const bossDb = testEnv.authenticatedContext(BOSS_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const userRef = bossDb.collection("users").doc(BOSS_UID);

  await assertSucceeds(
    userRef.set({
      userId: BOSS_UID,
      displayName: "Boss",
      languageMode: "AUTO",
      autoSpeak: true,
      autoRouting: true,
      preferredModel: "gemini-4-hydrogen",
      emergencyStopped: false,
      monthlyTokenBudget: 500000,
      tokensUsed: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    userRef.update({
      emergencyStopped: true,
      tokensUsed: 1200,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt update
  await assertFails(
    userRef.update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field
  await assertFails(
    userRef.update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("ChatMessage, MemoryItem, CorpTask, CorpReport, ApprovalRequest Kotlin-aligned CRUD", async () => {
  const bossDb = testEnv.authenticatedContext(BOSS_UID).firestore();
  const created = new Date(Date.now() - 5000);

  // ChatMessage create with department & list
  await assertSucceeds(
    bossDb.collection("users").doc(BOSS_UID).collection("messages").doc("msg_1").set({
      userId: BOSS_UID,
      role: "JARVIS",
      text: "Good evening, Boss. JARVIS is online.",
      modelUsed: "gemini-4-hydrogen",
      department: "FINANCE",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(bossDb.collection("users").doc(BOSS_UID).collection("messages").get());

  // Reject @DocumentId "id" field in payload
  await assertFails(
    bossDb.collection("users").doc(BOSS_UID).collection("messages").doc("msg_2").set({
      id: "msg_2",
      userId: BOSS_UID,
      role: "USER",
      text: "Hello",
      modelUsed: "gemini-4-hydrogen",
      createdAt: created,
      updatedAt: created,
    })
  );

  // CorpTask create, edit details, complete, reopen to PENDING, and reject invalid COMPLETED -> COMPLETED direct edit
  const taskRef = bossDb.collection("users").doc(BOSS_UID).collection("tasks").doc("task_1");
  await assertSucceeds(
    taskRef.set({
      userId: BOSS_UID,
      title: "Market Analysis",
      description: "Analyze AI assistant market",
      employeeId: "market_research",
      employeeName: "Market Research Analyst",
      department: "Finance",
      modelUsed: "gemini-4-hydrogen",
      status: "PENDING",
      priority: "HIGH",
      logs: ["Started task"],
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    taskRef.update({
      title: "Q4 Financial & Market Analysis",
      priority: "MEDIUM",
      status: "COMPLETED",
      resultSummary: "Detailed market summary completed.",
      logs: ["Started task", "Completed task"],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    taskRef.update({
      title: "Q4 Financial & Market Analysis (Edited)",
      priority: "HIGH",
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Task Manager allows reopening a COMPLETED task back to PENDING
  await assertSucceeds(
    taskRef.update({
      status: "PENDING",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // CorpReport create & list
  await assertSucceeds(
    bossDb.collection("users").doc(BOSS_UID).collection("reports").doc("rep_1").set({
      userId: BOSS_UID,
      title: "Competitor Brief",
      category: "RESEARCH",
      authorEmployee: "Deep Research Analyst",
      modelUsed: "gemini-4-hydrogen",
      summary: "Verified market report.",
      sources: ["https://example.com"],
      createdAt: created,
      updatedAt: created,
    })
  );

  // ApprovalRequest lifecycle
  const appRef = bossDb.collection("users").doc(BOSS_UID).collection("approvals").doc("app_1");
  await assertSucceeds(
    appRef.set({
      userId: BOSS_UID,
      actionType: "SEND_MESSAGE",
      recipient: "Ahmed",
      payloadText: "Meeting at 5 PM.",
      status: "PENDING",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    appRef.update({
      status: "EXECUTED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Terminal EXECUTED state cannot be re-opened
  await assertFails(
    appRef.update({
      status: "PENDING",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
