const FIRESTORE_API_BASE = "https://firestore.googleapis.com/v1";
const MAX_BATCH_WRITES = 500;
const MAX_TX_RETRIES = 5;

const SERVER_TIMESTAMP_SENTINEL = Symbol("SERVER_TIMESTAMP");

export class FirestoreTimestamp {
  constructor(seconds, nanoseconds = 0) {
    this.seconds = Math.floor(Number(seconds) || 0);
    this.nanoseconds = Math.floor(Number(nanoseconds) || 0);
  }

  toMillis() {
    return this.seconds * 1000 + Math.floor(this.nanoseconds / 1_000_000);
  }

  toDate() {
    return new Date(this.toMillis());
  }

  toIsoString() {
    const base = new Date(this.seconds * 1000);
    if (this.nanoseconds === 0) {
      return base.toISOString();
    }
    const isoPrefix = base.toISOString().slice(0, 19);
    const nanos = String(this.nanoseconds).padStart(9, "0").replace(/0+$/, "");
    return `${isoPrefix}.${nanos}Z`;
  }

  static fromMillis(ms) {
    const total = Number(ms);
    if (!Number.isFinite(total)) {
      throw new Error("Invalid timestamp milliseconds.");
    }
    const seconds = Math.floor(total / 1000);
    const remMs = total - seconds * 1000;
    return new FirestoreTimestamp(seconds, Math.round(remMs * 1_000_000));
  }

  static now(nowMs = Date.now()) {
    return FirestoreTimestamp.fromMillis(nowMs);
  }

  static fromIso(isoStr) {
    const s = String(isoStr || "").trim();
    const ms = Date.parse(s);
    if (!Number.isFinite(ms)) {
      throw new Error(`Invalid ISO timestamp: ${s}`);
    }
    const nanoMatch = s.match(/\.(\d+)Z$/);
    const seconds = Math.floor(ms / 1000);
    const nanoseconds = nanoMatch ? Number(nanoMatch[1].slice(0, 9).padEnd(9, "0")) : 0;
    return new FirestoreTimestamp(seconds, nanoseconds);
  }
}

export function serverTimestamp() {
  return SERVER_TIMESTAMP_SENTINEL;
}

export function isServerTimestamp(v) {
  return v === SERVER_TIMESTAMP_SENTINEL;
}

export function isFirestoreTimestamp(v) {
  return v instanceof FirestoreTimestamp;
}

export function encodeFirestoreValue(value) {
  if (value === null || value === undefined) {
    return { nullValue: null };
  }
  if (value instanceof FirestoreTimestamp) {
    return { timestampValue: value.toIsoString() };
  }
  if (value instanceof Date) {
    return { timestampValue: value.toISOString() };
  }
  if (typeof value === "boolean") {
    return { booleanValue: value };
  }
  if (typeof value === "number") {
    if (!Number.isFinite(value)) {
      throw new Error("Non-finite number cannot be stored in Firestore.");
    }
    if (Number.isInteger(value) && Number.isSafeInteger(value)) {
      return { integerValue: String(value) };
    }
    return { doubleValue: value };
  }
  if (typeof value === "string") {
    return { stringValue: value };
  }
  if (Array.isArray(value)) {
    return {
      arrayValue: {
        values: value.map((item) => encodeFirestoreValue(item))
      }
    };
  }
  if (typeof value === "object") {
    const fields = {};
    for (const [k, v] of Object.entries(value)) {
      if (v === undefined || isServerTimestamp(v)) continue;
      fields[k] = encodeFirestoreValue(v);
    }
    return { mapValue: { fields } };
  }
  throw new Error(`Unsupported Firestore value type: ${typeof value}`);
}

export function decodeFirestoreValue(value) {
  if (!value || typeof value !== "object") return undefined;
  if ("nullValue" in value) return null;
  if ("booleanValue" in value) return Boolean(value.booleanValue);
  if ("integerValue" in value) return Number(value.integerValue);
  if ("doubleValue" in value) return Number(value.doubleValue);
  if ("stringValue" in value) return String(value.stringValue);
  if ("timestampValue" in value) return FirestoreTimestamp.fromIso(value.timestampValue);
  if ("arrayValue" in value) {
    const vals = value.arrayValue?.values;
    return Array.isArray(vals) ? vals.map((item) => decodeFirestoreValue(item)) : [];
  }
  if ("mapValue" in value) {
    return decodeFirestoreFields(value.mapValue?.fields || {});
  }
  if ("referenceValue" in value) return String(value.referenceValue);
  if ("bytesValue" in value) return String(value.bytesValue);
  if ("geoPointValue" in value) return value.geoPointValue;
  return undefined;
}

export function decodeFirestoreFields(fields = {}) {
  const out = {};
  for (const [k, v] of Object.entries(fields)) {
    out[k] = decodeFirestoreValue(v);
  }
  return out;
}

function escapeFieldPathSegment(segment) {
  if (/^[a-zA-Z_][a-zA-Z0-9_]*$/.test(segment)) {
    return segment;
  }
  return `\`${String(segment).replace(/\\/g, "\\\\").replace(/`/g, "\\`")}\``;
}

function buildUpdatePayload(docName, data, { merge = false, isUpdate = false, currentDocument = null } = {}) {
  const fields = {};
  const fieldPaths = [];
  const updateTransforms = [];

  for (const [k, v] of Object.entries(data || {})) {
    if (v === undefined) continue;
    const escapedPath = escapeFieldPathSegment(k);
    if (isServerTimestamp(v)) {
      updateTransforms.push({
        fieldPath: escapedPath,
        setToServerValue: "REQUEST_TIME"
      });
      continue;
    }
    fields[k] = encodeFirestoreValue(v);
    if (merge || isUpdate) {
      fieldPaths.push(escapedPath);
    }
  }

  const write = {
    update: {
      name: docName,
      fields
    }
  };
  if (merge || isUpdate) {
    write.updateMask = { fieldPaths };
  }
  if (updateTransforms.length > 0) {
    write.updateTransforms = updateTransforms;
  }
  if (currentDocument) {
    write.currentDocument = currentDocument;
  } else if (isUpdate) {
    write.currentDocument = { exists: true };
  }
  return write;
}

function mapFirestoreOp(op) {
  switch (op) {
    case "==": return "EQUAL";
    case "!=": return "NOT_EQUAL";
    case "<": return "LESS_THAN";
    case "<=": return "LESS_THAN_OR_EQUAL";
    case ">": return "GREATER_THAN";
    case ">=": return "GREATER_THAN_OR_EQUAL";
    case "array-contains": return "ARRAY_CONTAINS";
    case "in": return "IN";
    case "not-in": return "NOT_IN";
    case "array-contains-any": return "ARRAY_CONTAINS_ANY";
    default:
      throw new Error(`Unsupported Firestore query operator: ${op}`);
  }
}

function isContentionError(status, bodyText) {
  if (status === 409) return true;
  if (status === 503 && /ABORTED|contention/i.test(bodyText || "")) return true;
  return /"status"\s*:\s*"ABORTED"/i.test(bodyText || "");
}

function generateAutoId() {
  return crypto.randomUUID().replace(/-/g, "").slice(0, 20);
}

/**
 * Firestore REST API v1 client implementing the exact Admin SDK interface subset
 * used by SpeakMate AI services (point CRUD, runQuery, batchGet, chunked batch commits,
 * and ACID transactions with rollback + bounded 409 ABORTED retry loop).
 */
export function createFirestoreRestClient({
  projectId,
  databaseId = "(default)",
  getAccessToken,
  fetchFn = globalThis.fetch,
  sleepFn = (ms) => new Promise((resolve) => setTimeout(resolve, ms)),
  maxTxRetries = MAX_TX_RETRIES
}) {
  if (!projectId) throw new Error("projectId is required for Firestore REST client.");
  if (typeof getAccessToken !== "function") throw new Error("getAccessToken is required.");

  const dbRoot = `projects/${projectId}/databases/${databaseId}`;
  const documentsBase = `${dbRoot}/documents`;
  const apiDbBase = `${FIRESTORE_API_BASE}/${documentsBase}`;

  function encodeDocPath(path) {
    return String(path)
      .split("/")
      .filter(Boolean)
      .map((seg) => encodeURIComponent(seg))
      .join("/");
  }

  function docFullName(path) {
    return `${documentsBase}/${String(path).replace(/^\/+/, "")}`;
  }

  function pathFromFullName(fullName) {
    const prefix = `${documentsBase}/`;
    if (String(fullName || "").startsWith(prefix)) {
      return fullName.slice(prefix.length);
    }
    const marker = "/documents/";
    const idx = String(fullName || "").indexOf(marker);
    return idx >= 0 ? fullName.slice(idx + marker.length) : String(fullName || "");
  }

  function docIdFromPath(path) {
    const parts = String(path || "").split("/").filter(Boolean);
    return parts[parts.length - 1] || "";
  }

  async function requestJson(url, options = {}) {
    const token = await getAccessToken();
    const res = await fetchFn(url, {
      ...options,
      headers: {
        "Content-Type": "application/json",
        Authorization: `Bearer ${token}`,
        ...(options.headers || {})
      }
    });
    const text = await res.text();
    let json = null;
    if (text) {
      try {
        json = JSON.parse(text);
      } catch {
        json = null;
      }
    }
    return { ok: res.ok, status: res.status, json, text };
  }

  function makeDocSnapshot(ref, rawDoc) {
    if (!rawDoc) {
      return {
        exists: false,
        id: ref.id,
        ref,
        updateTime: null,
        data: () => undefined
      };
    }
    const decoded = decodeFirestoreFields(rawDoc.fields || {});
    return {
      exists: true,
      id: ref.id,
      ref,
      updateTime: rawDoc.updateTime || null,
      data: () => decoded
    };
  }

  function createDocRef(path) {
    const cleanPath = String(path).replace(/^\/+/, "");
    const ref = {
      path: cleanPath,
      name: docFullName(cleanPath),
      id: docIdFromPath(cleanPath),
      collection(subName) {
        return createCollectionRef(`${cleanPath}/${String(subName).replace(/^\/+|\/+$/g, "")}`);
      },
      async get(txId = null) {
        const qs = txId ? `?transaction=${encodeURIComponent(txId)}` : "";
        const res = await requestJson(`${apiDbBase}/${encodeDocPath(cleanPath)}${qs}`, {
          method: "GET"
        });
        if (res.status === 404) {
          return makeDocSnapshot(ref, null);
        }
        if (!res.ok) {
          const err = new Error(`Firestore GET failed (${res.status}) for ${cleanPath}.`);
          err.status = isContentionError(res.status, res.text) ? 409 : 503;
          err.isContention = isContentionError(res.status, res.text);
          throw err;
        }
        return makeDocSnapshot(ref, res.json);
      },
      async set(data, options = {}) {
        const write = buildUpdatePayload(ref.name, data, { merge: options?.merge === true });
        await commitWrites([write]);
      },
      async update(patch, options = {}) {
        const write = buildUpdatePayload(ref.name, patch, {
          isUpdate: true,
          currentDocument: options?.currentDocument || { exists: true }
        });
        await commitWrites([write]);
      },
      async delete(options = {}) {
        const write = { delete: ref.name };
        if (options?.currentDocument) {
          write.currentDocument = options.currentDocument;
        }
        await commitWrites([write]);
      }
    };
    return ref;
  }

  function createQuery(collectionPath, filters = [], limitCount = null) {
    const cleanColPath = String(collectionPath).replace(/^\/+|\/+$/g, "");
    const parts = cleanColPath.split("/").filter(Boolean);
    const collectionId = parts[parts.length - 1];
    const parentPath = parts.slice(0, -1).join("/");
    const parentUrl = parentPath
      ? `${apiDbBase}/${encodeDocPath(parentPath)}:runQuery`
      : `${apiDbBase}:runQuery`;

    const query = {
      isFirestoreQuery: true,
      where(field, op, value) {
        return createQuery(cleanColPath, [...filters, { field, op, value }], limitCount);
      },
      limit(n) {
        const safeLimit = Math.max(1, Math.floor(Number(n) || 1));
        return createQuery(cleanColPath, filters, safeLimit);
      },
      async get(txId = null) {
        const structuredQuery = {
          from: [{ collectionId }]
        };
        if (filters.length === 1) {
          const f = filters[0];
          structuredQuery.where = {
            fieldFilter: {
              field: { fieldPath: f.field },
              op: mapFirestoreOp(f.op),
              value: encodeFirestoreValue(f.value)
            }
          };
        } else if (filters.length > 1) {
          structuredQuery.where = {
            compositeFilter: {
              op: "AND",
              filters: filters.map((f) => ({
                fieldFilter: {
                  field: { fieldPath: f.field },
                  op: mapFirestoreOp(f.op),
                  value: encodeFirestoreValue(f.value)
                }
              }))
            }
          };
        }
        if (limitCount !== null) {
          structuredQuery.limit = limitCount;
        }

        const body = { structuredQuery };
        if (txId) body.transaction = txId;

        const res = await requestJson(parentUrl, {
          method: "POST",
          body: JSON.stringify(body)
        });
        if (!res.ok) {
          const err = new Error(`Firestore runQuery failed (${res.status}) for ${cleanColPath}.`);
          err.status = isContentionError(res.status, res.text) ? 409 : 503;
          err.isContention = isContentionError(res.status, res.text);
          throw err;
        }

        const rows = Array.isArray(res.json) ? res.json : [];
        const docs = [];
        for (const row of rows) {
          if (row?.document?.name) {
            const ref = createDocRef(pathFromFullName(row.document.name));
            docs.push(makeDocSnapshot(ref, row.document));
          }
        }
        return {
          empty: docs.length === 0,
          size: docs.length,
          docs
        };
      }
    };
    return query;
  }

  function createCollectionRef(collectionPath) {
    const cleanColPath = String(collectionPath).replace(/^\/+|\/+$/g, "");
    const baseQuery = createQuery(cleanColPath);
    return {
      ...baseQuery,
      path: cleanColPath,
      doc(docId = null) {
        const id = docId !== null && docId !== undefined && String(docId).trim() !== ""
          ? String(docId).trim()
          : generateAutoId();
        return createDocRef(`${cleanColPath}/${id}`);
      }
    };
  }

  async function batchGet(refs, txId = null) {
    if (!Array.isArray(refs) || refs.length === 0) return [];
    const byName = new Map();
    const chunkSize = 100;
    for (let i = 0; i < refs.length; i += chunkSize) {
      const slice = refs.slice(i, i + chunkSize);
      const body = { documents: slice.map((r) => r.name) };
      if (txId) body.transaction = txId;
      const res = await requestJson(`${apiDbBase}:batchGet`, {
        method: "POST",
        body: JSON.stringify(body)
      });
      if (!res.ok) {
        const err = new Error(`Firestore batchGet failed (${res.status}).`);
        err.status = isContentionError(res.status, res.text) ? 409 : 503;
        err.isContention = isContentionError(res.status, res.text);
        throw err;
      }
      const rows = Array.isArray(res.json) ? res.json : [];
      for (const row of rows) {
        if (row?.found?.name) {
          byName.set(row.found.name, row.found);
        } else if (row?.missing) {
          byName.set(row.missing, null);
        }
      }
    }
    return refs.map((ref) => makeDocSnapshot(ref, byName.get(ref.name) || null));
  }

  async function commitWrites(writes, txId = null) {
    if (!Array.isArray(writes) || writes.length === 0) {
      if (!txId) return;
    }
    if (txId) {
      const res = await requestJson(`${apiDbBase}:commit`, {
        method: "POST",
        body: JSON.stringify({ transaction: txId, writes })
      });
      if (!res.ok) {
        const err = new Error(`Firestore commit failed (${res.status}).`);
        err.status = isContentionError(res.status, res.text) ? 409 : 503;
        err.isContention = isContentionError(res.status, res.text);
        throw err;
      }
      return res.json;
    }

    // Non-transactional writes chunked at 500 ops per HTTP request
    for (let i = 0; i < writes.length; i += MAX_BATCH_WRITES) {
      const chunk = writes.slice(i, i + MAX_BATCH_WRITES);
      const res = await requestJson(`${apiDbBase}:commit`, {
        method: "POST",
        body: JSON.stringify({ writes: chunk })
      });
      if (!res.ok) {
        const err = new Error(`Firestore batch commit failed (${res.status}).`);
        err.status = isContentionError(res.status, res.text) ? 409 : 503;
        err.isContention = isContentionError(res.status, res.text);
        throw err;
      }
    }
  }

  function batch() {
    const writes = [];
    return {
      set(ref, data, options = {}) {
        writes.push(buildUpdatePayload(ref.name, data, { merge: options?.merge === true }));
        return this;
      },
      update(ref, patch, options = {}) {
        writes.push(
          buildUpdatePayload(ref.name, patch, {
            isUpdate: true,
            currentDocument: options?.currentDocument || { exists: true }
          })
        );
        return this;
      },
      delete(ref, options = {}) {
        const write = { delete: ref.name };
        if (options?.currentDocument) {
          write.currentDocument = options.currentDocument;
        }
        writes.push(write);
        return this;
      },
      async commit() {
        await commitWrites(writes);
      }
    };
  }

  async function beginTransaction() {
    const res = await requestJson(`${apiDbBase}:beginTransaction`, {
      method: "POST",
      body: JSON.stringify({ options: { readWrite: {} } })
    });
    if (!res.ok || !res.json?.transaction) {
      const err = new Error(`Firestore beginTransaction failed (${res.status}).`);
      err.status = 503;
      throw err;
    }
    return res.json.transaction;
  }

  async function rollbackTransaction(txId) {
    try {
      await requestJson(`${apiDbBase}:rollback`, {
        method: "POST",
        body: JSON.stringify({ transaction: txId })
      });
    } catch {
      // Best-effort rollback
    }
  }

  async function runTransaction(updateFunction) {
    let lastErr = null;
    for (let attempt = 1; attempt <= maxTxRetries; attempt += 1) {
      const txId = await beginTransaction();
      const writes = [];
      const tx = {
        get(refOrQuery) {
          return refOrQuery.get(txId);
        },
        set(ref, data, options = {}) {
          writes.push(buildUpdatePayload(ref.name, data, { merge: options?.merge === true }));
          return tx;
        },
        update(ref, patch, options = {}) {
          writes.push(
            buildUpdatePayload(ref.name, patch, {
              isUpdate: true,
              currentDocument: options?.currentDocument || { exists: true }
            })
          );
          return tx;
        },
        delete(ref, options = {}) {
          const write = { delete: ref.name };
          if (options?.currentDocument) {
            write.currentDocument = options.currentDocument;
          }
          writes.push(write);
          return tx;
        }
      };

      try {
        const result = await updateFunction(tx);
        await commitWrites(writes, txId);
        return result;
      } catch (err) {
        await rollbackTransaction(txId);
        lastErr = err;
        if (err?.isContention && attempt < maxTxRetries) {
          const jitterMs = Math.floor(Math.random() * 40);
          await sleepFn(Math.min(800, 40 * 2 ** (attempt - 1)) + jitterMs);
          continue;
        }
        throw err;
      }
    }
    throw lastErr || new Error("Firestore transaction failed after max retries.");
  }

  return {
    collection: createCollectionRef,
    doc: createDocRef,
    batch,
    batchGet,
    commitWrites,
    runTransaction
  };
}
