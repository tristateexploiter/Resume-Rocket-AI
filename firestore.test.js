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

function validResumePayload(uid, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    title: "Staff Android Engineer Resume",
    fullName: "Alice Rivera",
    headline: "Staff Android Engineer | Kotlin & Jetpack Compose",
    email: "alice@example.com",
    phone: "555-0102",
    location: "Seattle, WA",
    links: "github.com/alice",
    summary: "8+ years shipping Android apps.",
    skills: ["Kotlin", "Jetpack Compose", "Coroutines"],
    experiences: [
      {
        company: "Northstar Labs",
        role: "Senior Android Engineer",
        period: "2021 - Present",
        location: "Seattle, WA",
        bullets: ["Reduced cold start time by 34% across 2M DAU."]
      }
    ],
    education: [
      {
        school: "University of Washington",
        degree: "B.S. Computer Science",
        period: "2014 - 2018",
        details: ""
      }
    ],
    certifications: ["Associate Android Developer"],
    templateId: "MODERN_SLATE",
    tailored: false,
    sourceResumeId: "",
    targetCompany: "",
    targetRole: "",
    lastAtsScore: -1,
    createdAt: now,
    updatedAt: now
  };
}

function validCoverLetterPayload(uid, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    title: "Acme Corp — Staff Android Engineer",
    resumeId: "res_1",
    company: "Acme Corp",
    roleTitle: "Staff Android Engineer",
    tone: "MODERN",
    recipientName: "Hiring Team",
    body: "Dear Hiring Team, I am excited to apply for the Staff Android Engineer role.",
    createdAt: now,
    updatedAt: now
  };
}

function validAtsReportPayload(uid, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    resumeId: "res_1",
    resumeTitle: "Staff Android Engineer Resume",
    targetRole: "Staff Android Engineer",
    jobDescriptionExcerpt: "Looking for Kotlin, Compose, GraphQL, CI/CD.",
    overallScore: 84,
    keywordMatchScore: 78,
    impactScore: 90,
    formattingScore: 88,
    matchedKeywords: ["Kotlin", "Jetpack Compose"],
    missingKeywords: ["GraphQL", "CI/CD"],
    strengths: ["Strong quantified cold-start metric."],
    improvements: ["Mention GraphQL if you have real production experience with it."],
    createdAt: now,
    updatedAt: now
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

test("Unauthenticated access is denied across all user collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/resumes`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/coverLetters`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/atsReports`).get());
  await assertFails(unauthDb.doc(`users/${ALICE_UID}/resumes/res_1`).set(validResumePayload(ALICE_UID)));
});

test("Owner can list, create, update, and delete valid resumes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb.collection("users").doc(ALICE_UID).collection("resumes").doc("res_1");

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("resumes").get());
  await assertSucceeds(ref.set(validResumePayload(ALICE_UID)));

  // Partial update on allowed resume fields succeeds
  await assertSucceeds(ref.update({
    summary: "Updated verified summary.",
    templateId: "CLASSIC_EXECUTIVE",
    updatedAt: new Date(Date.now() - 500)
  }));

  // Partial ATS score update succeeds
  await assertSucceeds(ref.update({
    lastAtsScore: 88,
    updatedAt: new Date(Date.now() - 300)
  }));

  // Reject immutable createdAt mutation
  await assertFails(ref.update({
    createdAt: new Date(Date.now() - 100),
    updatedAt: new Date(Date.now() - 100)
  }));

  // Reject ghost/extra fields (e.g., @DocumentId id or admin flag)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("resumes").doc("res_2").set({
      ...validResumePayload(ALICE_UID),
      id: "res_2"
    })
  );

  // Reject invalid template enum
  await assertFails(ref.update({
    templateId: "UNKNOWN_TEMPLATE",
    updatedAt: new Date(Date.now() - 200)
  }));

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("resumes").doc("res_future").set(
      validResumePayload(ALICE_UID, new Date(Date.now() + 60000))
    )
  );

  await assertSucceeds(ref.delete());
});

test("Cross-user access to resumes, coverLetters, and atsReports is denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc(`users/${BOB_UID}/resumes/bob_res`).set(validResumePayload(BOB_UID));
    await db.doc(`users/${BOB_UID}/coverLetters/bob_cl`).set(validCoverLetterPayload(BOB_UID));
    await db.doc(`users/${BOB_UID}/atsReports/bob_ats`).set(validAtsReportPayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection(`users/${BOB_UID}/resumes`).get());
  await assertFails(aliceDb.doc(`users/${BOB_UID}/resumes/bob_res`).get());
  await assertFails(aliceDb.doc(`users/${BOB_UID}/resumes/bob_res`).update({ title: "Hijacked" }));
  await assertFails(aliceDb.doc(`users/${BOB_UID}/coverLetters/bob_cl`).get());
  await assertFails(aliceDb.doc(`users/${BOB_UID}/atsReports/bob_ats`).get());
  await assertFails(aliceDb.doc(`users/${ALICE_UID}/resumes/spoof`).set(validResumePayload(BOB_UID)));
});

test("Owner can create, update, and delete coverLetters and atsReports", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const clRef = aliceDb.doc(`users/${ALICE_UID}/coverLetters/cl_1`);
  const atsRef = aliceDb.doc(`users/${ALICE_UID}/atsReports/ats_1`);

  await assertSucceeds(clRef.set(validCoverLetterPayload(ALICE_UID)));
  await assertSucceeds(clRef.update({
    body: "Revised cover letter body.",
    tone: "EXECUTIVE",
    updatedAt: new Date(Date.now() - 400)
  }));
  await assertFails(clRef.update({
    tone: "INVALID_TONE",
    updatedAt: new Date(Date.now() - 300)
  }));

  await assertSucceeds(atsRef.set(validAtsReportPayload(ALICE_UID)));
  await assertFails(atsRef.update({
    overallScore: 100,
    updatedAt: new Date(Date.now() - 300)
  }));
  await assertSucceeds(atsRef.delete());
  await assertSucceeds(clRef.delete());
});
