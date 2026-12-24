import test from "node:test";
import assert from "node:assert/strict";
import {
  FirestoreTimestamp,
  createFirestoreRestClient,
  decodeFirestoreFields,
  encodeFirestoreValue,
  serverTimestamp
} from "../src/firestoreRest.js";

test("Firestore REST value codec round-trips primitives, timestamps, arrays, and maps", () => {
  const ts = FirestoreTimestamp.fromMillis(1766577600123);
  const encoded = {
    str: encodeFirestoreValue("hello"),
    int: encodeFirestoreValue(42),
    dbl: encodeFirestoreValue(99.5),
    bool: encodeFirestoreValue(true),
    nul: encodeFirestoreValue(null),
    ts: encodeFirestoreValue(ts),
    arr: encodeFirestoreValue(["a", 1]),
    map: encodeFirestoreValue({ nested: true })
  };
  const decoded = decodeFirestoreFields(encoded);
  assert.equal(decoded.str, "hello");
  assert.equal(decoded.int, 42);
  assert.equal(decoded.dbl, 99.5);
  assert.equal(decoded.bool, true);
  assert.equal(decoded.nul, null);
  assert.ok(decoded.ts instanceof FirestoreTimestamp);
  assert.equal(decoded.ts.toMillis(), 1766577600123);
  assert.deepEqual(decoded.arr, ["a", 1]);
  assert.deepEqual(decoded.map, { nested: true });
});

test("Firestore REST client supports chunked batch commits, batchGet, update precondition, retry on 409, and rollback", async () => {
  const calls = [];
  let commitAttempts = 0;

  const fakeFetch = async (url, init = {}) => {
    const body = init.body ? JSON.parse(init.body) : null;
    calls.push({ url, method: init.method, body });

    if (url.endsWith(":beginTransaction")) {
      return new Response(JSON.stringify({ transaction: `tx_${calls.length}` }), { status: 200 });
    }
    if (url.endsWith(":rollback")) {
      return new Response("{}", { status: 200 });
    }
    if (url.endsWith(":batchGet")) {
      return new Response(
        JSON.stringify(
          body.documents.map((name, idx) =>
            idx === 0
              ? { found: { name, fields: { count: { integerValue: "5" } }, updateTime: "2026-12-24T00:00:00Z" } }
              : { missing: name }
          )
        ),
        { status: 200 }
      );
    }
    if (url.endsWith(":runQuery")) {
      return new Response(
        JSON.stringify([
          { document: { name: "projects/p1/databases/db1/documents/users/u1", fields: { active: { booleanValue: true } } } }
        ]),
        { status: 200 }
      );
    }
    if (url.endsWith(":commit")) {
      if (body.transaction) {
        commitAttempts += 1;
        if (commitAttempts === 1) {
          return new Response(JSON.stringify({ error: { status: "ABORTED" } }), { status: 409 });
        }
      }
      return new Response("{}", { status: 200 });
    }
    if (init.method === "GET") {
      return new Response(
        JSON.stringify({
          name: "projects/p1/databases/db1/documents/users/u1",
          fields: { count: { integerValue: "3" } },
          updateTime: "2026-12-24T00:00:00Z"
        }),
        { status: 200 }
      );
    }
    return new Response("{}", { status: 404 });
  };

  const db = createFirestoreRestClient({
    projectId: "p1",
    databaseId: "db1",
    getAccessToken: async () => "tok",
    fetchFn: fakeFetch,
    sleepFn: async () => {}
  });

  // Chunked batch commit > 500 ops splits into 2 HTTP calls
  const batch = db.batch();
  for (let i = 0; i < 505; i += 1) {
    batch.set(db.collection("items").doc(`i${i}`), { idx: i });
  }
  await batch.commit();
  const nonTxCommits = calls.filter((c) => c.url.endsWith(":commit") && !c.body.transaction);
  assert.equal(nonTxCommits.length, 2);
  assert.equal(nonTxCommits[0].body.writes.length, 500);
  assert.equal(nonTxCommits[1].body.writes.length, 5);

  // batchGet returns found + missing snapshots
  const snaps = await db.batchGet([db.collection("users").doc("u1"), db.collection("users").doc("u2")]);
  assert.equal(snaps[0].exists, true);
  assert.equal(snaps[0].data().count, 5);
  assert.equal(snaps[0].updateTime, "2026-12-24T00:00:00Z");
  assert.equal(snaps[1].exists, false);

  // runQuery decodes documents
  const qSnap = await db.collection("users").where("active", "==", true).limit(10).get();
  assert.equal(qSnap.size, 1);
  assert.equal(qSnap.docs[0].id, "u1");

  // runTransaction retries on 409 ABORTED, rolls back first attempt, encodes REQUEST_TIME + exists precondition
  const result = await db.runTransaction(async (tx) => {
    const docSnap = await tx.get(db.collection("users").doc("u1"));
    tx.update(db.collection("users").doc("u1"), {
      count: docSnap.data().count + 1,
      updatedAt: serverTimestamp()
    });
    return "ok";
  });
  assert.equal(result, "ok");
  assert.equal(commitAttempts, 2);
  const lastTxCommit = calls.filter((c) => c.url.endsWith(":commit") && c.body.transaction).at(-1);
  assert.deepEqual(lastTxCommit.body.writes[0].currentDocument, { exists: true });
  assert.deepEqual(lastTxCommit.body.writes[0].updateTransforms, [
    { fieldPath: "updatedAt", setToServerValue: "REQUEST_TIME" }
  ]);
  assert.equal(calls.filter((c) => c.url.endsWith(":rollback")).length, 1);

  // Error inside transaction rolls back and propagates
  const rollbackBefore = calls.filter((c) => c.url.endsWith(":rollback")).length;
  await assert.rejects(
    () =>
      db.runTransaction(async () => {
        throw new Error("business failure");
      }),
    /business failure/
  );
  assert.equal(calls.filter((c) => c.url.endsWith(":rollback")).length, rollbackBefore + 1);
});
