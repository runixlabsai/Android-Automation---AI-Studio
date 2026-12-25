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

test("Unauthenticated user: denied across OmniChat collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/notes`).get());
  await assertFails(
    unauthDb.doc(`users/${ALICE_UID}/notes/n1`).set({
      userId: ALICE_UID,
      title: "Unauthorized",
      body: "No auth",
      tags: [],
      departmentCode: "OPS",
      securityClearance: "standard",
      source: "manual",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/agents`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/graphNodes`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/chatMessages`).get());
});

test("Notes Vault: owner CRUD succeeds, shadow keys/future timestamps/cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/notes/note_1`).set({
      userId: ALICE_UID,
      title: "Runbook Summary",
      body: "Verified Tailscale diagnostics and approval queue.",
      tags: ["ops", "runbook"],
      departmentCode: "OPS",
      securityClearance: "standard",
      source: "manual",
      createdAt: created,
      updatedAt: created,
    })
  );

  // List empty or populated subcollection matches Kotlin observeNotes()
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/notes`).get());

  // Partial update preserves immutable createdAt & userId
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/notes/note_1`).update({
      title: "Runbook Summary v2",
      updatedAt: updated,
    })
  );

  // Reject cross-user read and write
  await assertFails(bobDb.doc(`users/${ALICE_UID}/notes/note_1`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/notes`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/notes/note_1`).delete());

  // Reject shadow field (`isAdmin` or `@DocumentId` `id`)
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/notes/note_bad`).set({
      id: "note_bad",
      userId: ALICE_UID,
      title: "Bad Note",
      body: "Has id field",
      tags: [],
      departmentCode: "OPS",
      securityClearance: "standard",
      source: "manual",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject tampered future timestamp
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/notes/note_future`).set({
      userId: ALICE_UID,
      title: "Future Note",
      body: "Clock skew test",
      tags: [],
      departmentCode: "OPS",
      securityClearance: "standard",
      source: "manual",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: created,
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/notes/note_1`).update({
      createdAt: updated,
      updatedAt: updated,
    })
  );
});

test("Agent Studio: valid persona create/update and invalid clearance rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/agents/agent_gov`).set({
      userId: ALICE_UID,
      name: "Governance Analyst",
      role: "Security & Runbook Review",
      systemPrompt: "Review Android automation logs concisely and flag risky commands.",
      departmentCode: "SEC",
      securityClearance: "elevated",
      toolset: ["audit", "diff", "pii-mask"],
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/agents/agent_gov`).update({
      active: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid clearance enum
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/agents/agent_bad`).set({
      userId: ALICE_UID,
      name: "Bad Agent",
      role: "Role",
      systemPrompt: "Prompt",
      departmentCode: "SEC",
      securityClearance: "superadmin",
      toolset: [],
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Knowledge Graph: batch node + edge create succeeds, orphan edge fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  // Orphan edge without existing target nodes must fail
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/graphEdges/edge_orphan`).set({
      userId: ALICE_UID,
      fromNodeId: "node_missing_1",
      toNodeId: "node_missing_2",
      relationLabel: "depends_on",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Atomic batch write creating both nodes and connecting edge succeeds (existsAfter)
  const batch = aliceDb.batch();
  batch.set(aliceDb.doc(`users/${ALICE_UID}/graphNodes/node_a`), {
    userId: ALICE_UID,
    label: "Tailscale Client",
    entityType: "Service",
    description: "Secure transport layer for remote Termux commands.",
    departmentCode: "OPS",
    sourceRef: "extraction_1",
    createdAt: now,
    updatedAt: now,
  });
  batch.set(aliceDb.doc(`users/${ALICE_UID}/graphNodes/node_b`), {
    userId: ALICE_UID,
    label: "Approval Queue",
    entityType: "Policy",
    description: "Blocks shell execution until explicitly approved.",
    departmentCode: "SEC",
    sourceRef: "extraction_1",
    createdAt: now,
    updatedAt: now,
  });
  batch.set(aliceDb.doc(`users/${ALICE_UID}/graphEdges/edge_ab`), {
    userId: ALICE_UID,
    fromNodeId: "node_a",
    toNodeId: "node_b",
    relationLabel: "gated_by",
    createdAt: now,
    updatedAt: now,
  });
  await assertSucceeds(batch.commit());
});

test("Chat Messages & Extractions: create and delete allowed, update denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 3000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/chatMessages/msg_1`).set({
      userId: ALICE_UID,
      role: "user",
      content: "Summarize pending diagnostics.",
      agentId: "default",
      agentName: "Command Copilot",
      piiRedactedCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/chatMessages/msg_1`).update({
      content: "Tampered history",
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/extractions/ext_1`).set({
      userId: ALICE_UID,
      sourceTitle: "audit-sample.log",
      summary: "All checks passed with zero high-risk executions.",
      actionItems: ["Review patch diff"],
      riskFlags: [],
      entityCount: 2,
      edgeCount: 1,
      originalBytes: 1200,
      compressedBytes: 420,
      piiRedactedCount: 1,
      departmentCode: "OPS",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/extractions/ext_1`).update({
      summary: "Tampered summary",
    })
  );
});

test("Private ABAC profile: owner-only read/write", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/private/profile`).set({
      userId: ALICE_UID,
      displayName: "Alice Ops",
      departmentCode: "OPS",
      securityClearance: "elevated",
      piiMaskEnabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(bobDb.doc(`users/${ALICE_UID}/private/profile`).get());
});
