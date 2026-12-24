const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");
const pastTs = () => new Date(Date.now() - 2000);

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_user_01";
const BOB_UID = "bob_user_02";
const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validBuildPayload(uid, overrides = {}) {
  return {
    userId: uid,
    userEmail: "ayman59011@gmail.com",
    projectId: "proj_01",
    projectName: "MyAndroidApp",
    buildType: "DEBUG",
    status: "VERIFYING_DEPS",
    currentStepIndex: 0,
    totalSteps: 6,
    currentStepName: "Verifying Dependencies",
    progressPercent: 10,
    verifiedDependencies: ["androidx.core:core-ktx:1.13.1"],
    failedDependencies: [],
    recentLogs: ["[DEPS] Resolving androidx.core:core-ktx:1.13.1 via Google Maven..."],
    errorMessage: "",
    artifactName: "",
    artifactSizeBytes: 0,
    artifactSha256: "",
    durationMs: 120,
    createdAt: pastTs(),
    updatedAt: pastTs(),
    ...overrides,
  };
}

function validProjectPayload(uid, overrides = {}) {
  return {
    userId: uid,
    userEmail: "ayman59011@gmail.com",
    name: "MyAndroidApp",
    packageName: "com.example.myandroidapp",
    projectType: "Kotlin Compose",
    targetSdk: 36,
    dependenciesCount: 4,
    lastBuildStatus: "NONE",
    lastBuildId: "",
    createdAt: pastTs(),
    updatedAt: pastTs(),
    ...overrides,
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

test("Unauthenticated user cannot read or list builds", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("builds").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("builds").doc("build_1").get());
});

test("Unauthenticated user cannot create a build record", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("builds").doc("build_1").set(validBuildPayload(ALICE_UID))
  );
});

test("Authenticated owner can create and stream live updates to a build record until terminal state", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const buildRef = aliceDb.collection("users").doc(ALICE_UID).collection("builds").doc("build_101");

  await assertSucceeds(buildRef.set(validBuildPayload(ALICE_UID)));

  // Live intermediate progress update
  await assertSucceeds(
    buildRef.update({
      status: "BUILDING",
      currentStepIndex: 3,
      currentStepName: "D8 Dex Compilation",
      progressPercent: 60,
      recentLogs: ["[DEPS] Verified", "[AAPT2] Resources compiled", "[D8] Dexing bytecode..."],
      durationMs: 1450,
      updatedAt: pastTs(),
    })
  );

  // Transition to terminal SUCCESS state
  await assertSucceeds(
    buildRef.update({
      status: "SUCCESS",
      currentStepIndex: 5,
      currentStepName: "APK Packaged",
      progressPercent: 100,
      artifactName: "MyAndroidApp-debug.apk",
      artifactSizeBytes: 2457600,
      artifactSha256: "abc123def456",
      durationMs: 3200,
      updatedAt: pastTs(),
    })
  );

  // Subsequent update after terminal state must fail (Terminal State Locking)
  await assertFails(
    buildRef.update({
      progressPercent: 50,
      updatedAt: pastTs(),
    })
  );
});

test("Authenticated owner can list their own builds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("builds").doc("build_list_1").set(validBuildPayload(ALICE_UID))
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("builds").get());
});

test("Cross-user access: Bob cannot read, list, create, update, or delete Alice's builds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceBuildRef = aliceDb.collection("users").doc(ALICE_UID).collection("builds").doc("build_alice_1");
  await assertSucceeds(aliceBuildRef.set(validBuildPayload(ALICE_UID)));

  const bobLookingAtAlice = bobDb.collection("users").doc(ALICE_UID).collection("builds").doc("build_alice_1");
  await assertFails(bobLookingAtAlice.get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("builds").get());
  await assertFails(bobLookingAtAlice.update({ progressPercent: 99, updatedAt: pastTs() }));
  await assertFails(bobLookingAtAlice.delete());

  // Bob trying to spoof Alice's userId under Bob's own path must also fail
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).collection("builds").doc("build_spoof").set(validBuildPayload(ALICE_UID))
  );
});

test("Shadow update / Ghost field / Invalid enum / ID poisoning rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const colRef = aliceDb.collection("users").doc(ALICE_UID).collection("builds");

  // Ghost field on create
  await assertFails(colRef.doc("build_ghost").set(validBuildPayload(ALICE_UID, { isVerified: true })));

  // Invalid status enum
  await assertFails(colRef.doc("build_bad_status").set(validBuildPayload(ALICE_UID, { status: "HACKED" })));

  // Invalid progressPercent out of range
  await assertFails(colRef.doc("build_bad_pct").set(validBuildPayload(ALICE_UID, { progressPercent: 500 })));

  // Invalid document ID format
  await assertFails(colRef.doc("bad id!@#").set(validBuildPayload(ALICE_UID)));
});

test("SyncedProject CRUD & cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const projRef = aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_01");

  await assertSucceeds(projRef.set(validProjectPayload(ALICE_UID)));
  await assertSucceeds(projRef.update({ lastBuildStatus: "SUCCESS", lastBuildId: "build_101", updatedAt: pastTs() }));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("projects").get());

  // Bob denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_01").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("projects").get());
});

function validSettingsPayload(uid, overrides = {}) {
  return {
    userId: uid,
    userEmail: "ayman59011@gmail.com",
    themeMode: "WARM_ESPRESSO",
    accentColor: "PEACH",
    customAccentHex: "",
    customBgHex: "",
    appFont: "SYSTEM",
    appTextScale: 1.0,
    customSyntaxKeywordHex: "#FF7B72",
    customSyntaxFunctionHex: "#D2A8FF",
    customSyntaxStringHex: "#A5D6FF",
    customSyntaxCommentHex: "#8B949E",
    customSyntaxNumberHex: "#79C0FF",
    editorFontSize: 14,
    editorKeymap: "DEFAULT",
    customKeymapBindings: "",
    autoTrimWhitespace: true,
    showLineNumbers: true,
    enableFirK2: true,
    createdAt: pastTs(),
    updatedAt: pastTs(),
    ...overrides,
  };
}

test("UserCloudSettings owner sync, validation bounds, and cross-user isolation", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const alicePrefRef = aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("preferences");

  // Unauthenticated denied
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("settings").doc("preferences").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("settings").doc("preferences").set(validSettingsPayload(ALICE_UID)));

  // Owner create & update succeed
  await assertSucceeds(alicePrefRef.set(validSettingsPayload(ALICE_UID)));
  await assertSucceeds(alicePrefRef.update({ editorFontSize: 16, themeMode: "AMOLED_DARK", updatedAt: pastTs() }));
  await assertSucceeds(alicePrefRef.get());

  // Invalid bounds or extra fields fail
  await assertFails(alicePrefRef.update({ editorFontSize: 99, updatedAt: pastTs() }));
  await assertFails(alicePrefRef.update({ adminOverride: true, updatedAt: pastTs() }));

  // Bob cannot read or write Alice's settings
  const bobLookingAtAlice = bobDb.collection("users").doc(ALICE_UID).collection("settings").doc("preferences");
  await assertFails(bobLookingAtAlice.get());
  await assertFails(bobLookingAtAlice.set(validSettingsPayload(ALICE_UID)));
});
