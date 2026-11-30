const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const CAPTAIN_ALICE = "captain_alice_47";
const CAPTAIN_BOB = "captain_bob_47";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function nowMinus(ms = 1500) {
  return new Date(Date.now() - ms);
}

function validCaptainPayload(uid) {
  const ts = nowMinus(5000);
  return {
    userId: uid,
    displayName: "Adam Edward Cornelius",
    email: "captain@gmail.com",
    wardNumber: 47,
    precinctNumber: 14,
    githubOwner: "sondaz-ward47",
    githubRepo: "ward47-precinct-polls",
    githubBranch: "main",
    voterFilePath: "voters/ward47_precinct14_voters.csv",
    resultsFilePath: "results/ward47_precinct14_results.json",
    createdAt: ts,
    updatedAt: ts,
  };
}

function validVoterPayload(uid) {
  const ts = nowMinus(5000);
  return {
    userId: uid,
    wardNumber: 47,
    precinctNumber: 14,
    fullName: "Adam Edward Cornelius",
    streetAddress: "4601 N Paulina St.",
    unit: "Ste 402",
    city: "Chicago",
    state: "IL",
    zipCode: "60640",
    latitude: 41.9655,
    longitude: -87.6716,
    doorStatus: "NOT_VISITED",
    partyTag: "Registered Voter",
    createdAt: ts,
    updatedAt: ts,
  };
}

function validPollResponsePayload(uid, voterId = "voter_paulina_4601") {
  const ts = nowMinus(5000);
  return {
    userId: uid,
    voterId,
    voterName: "Adam Edward Cornelius",
    voterAddress: "4601 N Paulina St. Ste 402, Chicago, IL 60640",
    wardNumber: 47,
    precinctNumber: 14,
    captainEmail: "captain@gmail.com",
    q1AldermanSentiment: "Positive",
    q2KnowsCivicAssembly: "Yes",
    q3SupportsCivicAssembly: "Yes",
    doorNote: "Interested in 47th Ward Civic Assembly.",
    syncedToGithub: false,
    createdAt: ts,
    updatedAt: ts,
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

test("Unauthenticated users cannot read or write captain profiles, voters, or poll responses", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(CAPTAIN_ALICE).get());
  await assertFails(unauthDb.collection("users").doc(CAPTAIN_ALICE).set(validCaptainPayload(CAPTAIN_ALICE)));
  await assertFails(unauthDb.collection("users").doc(CAPTAIN_ALICE).collection("voters").get());
  await assertFails(unauthDb.collection("users").doc(CAPTAIN_ALICE).collection("poll_responses").get());
});

test("Captain profile: owner create, precinct/GitHub updates succeed; shadow fields and email spoofing fail", async () => {
  const aliceDb = testEnv.authenticatedContext(CAPTAIN_ALICE).firestore();
  const profileRef = aliceDb.collection("users").doc(CAPTAIN_ALICE);

  await assertSucceeds(profileRef.set(validCaptainPayload(CAPTAIN_ALICE)));
  await assertSucceeds(profileRef.get());

  // Action: update precinct assignment
  await assertSucceeds(profileRef.update({
    precinctNumber: 22,
    voterFilePath: "voters/ward47_precinct22_voters.csv",
    resultsFilePath: "results/ward47_precinct22_results.json",
    updatedAt: nowMinus(500),
  }));

  // Action: update GitHub sync metadata
  await assertSucceeds(profileRef.update({
    githubOwner: "ward47-dsa",
    githubRepo: "sondaz-data",
    githubBranch: "main",
    lastGithubSyncAt: "2026-11-30T12:30:00Z",
    lastCommitSha: "abc1234",
    updatedAt: nowMinus(400),
  }));

  // Reject immutable email mutation
  await assertFails(profileRef.update({
    email: "spoofed@gmail.com",
    updatedAt: nowMinus(300),
  }));

  // Reject shadow field injection
  await assertFails(profileRef.update({
    isAdmin: true,
    updatedAt: nowMinus(200),
  }));

  // Reject cross-user read/write
  const bobDb = testEnv.authenticatedContext(CAPTAIN_BOB).firestore();
  await assertFails(bobDb.collection("users").doc(CAPTAIN_ALICE).get());
  await assertFails(bobDb.collection("users").doc(CAPTAIN_ALICE).update({
    precinctNumber: 9,
    updatedAt: nowMinus(100),
  }));
});

test("Voter records: Kotlin-aligned create, list (including empty), doorStatus update succeed; invalid status & cross-user fail", async () => {
  const aliceDb = testEnv.authenticatedContext(CAPTAIN_ALICE).firestore();
  const votersCol = aliceDb.collection("users").doc(CAPTAIN_ALICE).collection("voters");

  // Empty subcollection list must succeed
  await assertSucceeds(votersCol.get());

  // Valid create (no 'id' field)
  const voterRef = votersCol.doc("voter_paulina_4601");
  await assertSucceeds(voterRef.set(validVoterPayload(CAPTAIN_ALICE)));

  // Valid partial doorStatus update
  await assertSucceeds(voterRef.update({
    doorStatus: "POLLED",
    updatedAt: nowMinus(500),
  }));

  // Reject invalid enum status
  await assertFails(voterRef.update({
    doorStatus: "INVALID_STATUS",
    updatedAt: nowMinus(400),
  }));

  // Reject @DocumentId 'id' field injection on create
  await assertFails(votersCol.doc("voter_bad_id").set({
    ...validVoterPayload(CAPTAIN_ALICE),
    id: "voter_bad_id",
  }));

  // Reject future timestamp tampering
  await assertFails(votersCol.doc("voter_future_ts").set({
    ...validVoterPayload(CAPTAIN_ALICE),
    createdAt: new Date(Date.now() + 60000),
    updatedAt: new Date(Date.now() + 60000),
  }));

  // Reject cross-user list/read/delete
  const bobDb = testEnv.authenticatedContext(CAPTAIN_BOB).firestore();
  await assertFails(bobDb.collection("users").doc(CAPTAIN_ALICE).collection("voters").get());
  await assertFails(bobDb.collection("users").doc(CAPTAIN_ALICE).collection("voters").doc("voter_paulina_4601").delete());
});

test("Poll responses: 3-question create, edit, GitHub sync flag update succeed; immutable voterId/createdAt & cross-user fail", async () => {
  const aliceDb = testEnv.authenticatedContext(CAPTAIN_ALICE).firestore();
  const responsesCol = aliceDb.collection("users").doc(CAPTAIN_ALICE).collection("poll_responses");

  // Empty list query succeeds
  await assertSucceeds(responsesCol.get());

  // Create valid 3-question response
  const respRef = responsesCol.doc("resp_4601_1");
  await assertSucceeds(respRef.set(validPollResponsePayload(CAPTAIN_ALICE)));

  // Action: edit 3-question answers
  await assertSucceeds(respRef.update({
    q1AldermanSentiment: "Negative",
    q2KnowsCivicAssembly: "Somewhat",
    q3SupportsCivicAssembly: "Unsure",
    doorNote: "Updated after follow-up chat.",
    syncedToGithub: false,
    updatedAt: nowMinus(500),
  }));

  // Action: mark synced to GitHub
  await assertSucceeds(respRef.update({
    syncedToGithub: true,
    updatedAt: nowMinus(400),
  }));

  // Reject mutating immutable voterId or createdAt
  await assertFails(respRef.update({
    voterId: "other_voter",
    updatedAt: nowMinus(300),
  }));
  await assertFails(respRef.update({
    createdAt: nowMinus(200),
    updatedAt: nowMinus(200),
  }));

  // Reject cross-user read or write
  const bobDb = testEnv.authenticatedContext(CAPTAIN_BOB).firestore();
  await assertFails(bobDb.collection("users").doc(CAPTAIN_ALICE).collection("poll_responses").get());
  await assertFails(bobDb.collection("users").doc(CAPTAIN_ALICE).collection("poll_responses").doc("resp_4601_1").set(validPollResponsePayload(CAPTAIN_BOB)));
});
