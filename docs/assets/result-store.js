export const RESULT_LIFETIME = 60 * 60 * 1000;
const STORE = "results";
const CREATED = "created";
const updates =
  typeof BroadcastChannel === "function"
    ? new BroadcastChannel("toolx-results")
    : null;

function openDatabase() {
  return new Promise((resolve, reject) => {
    const request = indexedDB.open("toolx-results", 2);
    request.onupgradeneeded = ({ oldVersion }) => {
      const store =
        oldVersion === 0
          ? request.result.createObjectStore(STORE)
          : request.transaction.objectStore(STORE);
      store.createIndex(CREATED, CREATED);
      if (oldVersion > 0) {
        const existing = store.openCursor();
        existing.onsuccess = () => {
          const cursor = existing.result;
          if (!cursor) return;
          if (resultExpiresAt(cursor.value) <= Date.now()) cursor.delete();
          cursor.continue();
        };
      }
    };
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error);
  });
}

async function transact(mode, work) {
  const database = await openDatabase();
  try {
    return await new Promise((resolve, reject) => {
      const transaction = database.transaction(STORE, mode);
      let result;
      transaction.oncomplete = () => resolve(result);
      transaction.onabort = () =>
        reject(
          transaction.error ?? new Error("Result storage was interrupted."),
        );
      work(transaction.objectStore(STORE), (value) => {
        result = value;
      });
    });
  } finally {
    database.close();
  }
}

export function resultExpiresAt(data) {
  return Number.isFinite(data?.created) ? data.created + RESULT_LIFETIME : 0;
}

export function readResult(id) {
  return transact("readwrite", (store, setResult) => {
    const request = store.get(id);
    request.onsuccess = () => {
      const result = request.result;
      if (result && resultExpiresAt(result) <= Date.now()) store.delete(id);
      else setResult(result);
    };
  });
}

export async function saveResult(data) {
  const outputs = [];
  for (const { blob, name } of data.outputs) {
    outputs.push({ name, type: blob.type, bytes: await blob.arrayBuffer() });
  }
  await pruneExpiredResults();
  const id = crypto.randomUUID();
  await transact("readwrite", (store) => {
    store.add({ ...data, outputs, created: Date.now() }, id);
  });
  updates?.postMessage("saved");
  return id;
}

export function pruneExpiredResults() {
  const now = Date.now();
  return transact("readwrite", (store, setResult) => {
    // Walk the timestamp index without deserializing any of the file contents.
    const request = store.index(CREATED).openKeyCursor();
    request.onsuccess = () => {
      const cursor = request.result;
      if (!cursor || cursor.key + RESULT_LIFETIME > now) {
        setResult(cursor ? cursor.key + RESULT_LIFETIME : Infinity);
        return;
      }
      store.delete(cursor.primaryKey);
      cursor.continue();
    };
  });
}

export function startResultCleanup() {
  let timer;
  let revision = 0;
  async function sweep() {
    const current = ++revision;
    clearTimeout(timer);
    try {
      const nextExpiry = await pruneExpiredResults();
      if (current === revision) {
        const delay = Math.min(
          nextExpiry - Date.now(),
          updates ? Infinity : 5 * 60 * 1000,
        );
        if (Number.isFinite(delay))
          timer = setTimeout(sweep, Math.max(0, delay));
      }
    } catch {
      // A browser that disables IndexedDB can still browse the site.
    }
  }
  updates?.addEventListener("message", sweep);
  window.addEventListener("pageshow", sweep);
  document.addEventListener("visibilitychange", () => {
    if (!document.hidden) void sweep();
  });
  void sweep();
}
