type PendingDraft<T extends Record<string, unknown>> = {
  payload: T;
  version: number;
  updatedAt: string;
};

const CACHE_PREFIX = "auralife:pending-draft:";
const KEY_PREFIX = "auralife:draft-key:";

function cacheKey(userId: string, formKey: string, entityId: string | null): string {
  return `${CACHE_PREFIX}${userId}:${formKey}:${entityId ?? "none"}`;
}

function encode(bytes: Uint8Array): string {
  let binary = "";
  bytes.forEach((byte) => { binary += String.fromCharCode(byte); });
  return btoa(binary);
}

function decode(value: string): ArrayBuffer {
  const decoded = Uint8Array.from(atob(value), (character) => character.charCodeAt(0));
  const buffer = new ArrayBuffer(decoded.byteLength);
  new Uint8Array(buffer).set(decoded);
  return buffer;
}

async function encryptionKey(userId: string, create: boolean): Promise<CryptoKey | null> {
  const storageKey = `${KEY_PREFIX}${userId}`;
  let encoded = sessionStorage.getItem(storageKey);
  if (!encoded && create) {
    const raw = crypto.getRandomValues(new Uint8Array(32));
    encoded = encode(raw);
    sessionStorage.setItem(storageKey, encoded);
  }
  if (!encoded) return null;
  return crypto.subtle.importKey("raw", decode(encoded), { name: "AES-GCM" }, false, [
    "encrypt",
    "decrypt",
  ]);
}

export async function cachePendingDraft<T extends Record<string, unknown>>(
  userId: string,
  formKey: string,
  entityId: string | null,
  draft: PendingDraft<T>,
): Promise<void> {
  if (typeof window === "undefined" || !crypto.subtle) {
    throw new Error("Encrypted offline draft storage is unavailable in this browser.");
  }
  const key = await encryptionKey(userId, true);
  if (!key) throw new Error("A secure key for this draft could not be created.");
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const clearText = new TextEncoder().encode(JSON.stringify(draft));
  const encrypted = await crypto.subtle.encrypt({ name: "AES-GCM", iv }, key, clearText);
  localStorage.setItem(
    cacheKey(userId, formKey, entityId),
    JSON.stringify({ iv: encode(iv), data: encode(new Uint8Array(encrypted)) }),
  );
}

export async function readPendingDraft<T extends Record<string, unknown>>(
  userId: string,
  formKey: string,
  entityId: string | null,
): Promise<PendingDraft<T> | null> {
  if (typeof window === "undefined") return null;
  const storageKey = cacheKey(userId, formKey, entityId);
  const stored = localStorage.getItem(storageKey);
  if (!stored) return null;

  const key = await encryptionKey(userId, false);
  if (!key) {
    localStorage.removeItem(storageKey);
    return null;
  }

  try {
    const encrypted = JSON.parse(stored) as { iv?: unknown; data?: unknown };
    if (typeof encrypted.iv !== "string" || typeof encrypted.data !== "string") {
      throw new Error("The encrypted draft has an invalid format.");
    }
    const clearText = await crypto.subtle.decrypt(
      { name: "AES-GCM", iv: decode(encrypted.iv) },
      key,
      decode(encrypted.data),
    );
    const draft = JSON.parse(new TextDecoder().decode(clearText)) as PendingDraft<T>;
    if (
      typeof draft.version !== "number" ||
      typeof draft.updatedAt !== "string" ||
      !draft.payload ||
      typeof draft.payload !== "object"
    ) {
      throw new Error("The encrypted draft has invalid content.");
    }
    return draft;
  } catch (cause) {
    localStorage.removeItem(storageKey);
    throw cause instanceof Error
      ? cause
      : new Error("The encrypted draft could not be recovered.");
  }
}

export async function clearPendingDraft<T extends Record<string, unknown>>(
  userId: string,
  formKey: string,
  entityId: string | null,
  onlyWhenPayloadMatches?: string,
): Promise<void> {
  const key = cacheKey(userId, formKey, entityId);
  if (onlyWhenPayloadMatches) {
    const pending = await readPendingDraft<T>(userId, formKey, entityId);
    if (!pending || JSON.stringify(pending.payload) !== onlyWhenPayloadMatches) return;
  }
  localStorage.removeItem(key);
}

export function clearDraftCacheForUser(userId: string | null): void {
  if (typeof window === "undefined") return;
  const userIds = new Set<string>();
  if (userId) {
    userIds.add(userId);
  } else {
    for (let index = 0; index < sessionStorage.length; index += 1) {
      const key = sessionStorage.key(index);
      if (key?.startsWith(KEY_PREFIX)) userIds.add(key.slice(KEY_PREFIX.length));
    }
  }
  for (const id of userIds) {
    const prefix = `${CACHE_PREFIX}${id}:`;
    for (let index = localStorage.length - 1; index >= 0; index -= 1) {
      const key = localStorage.key(index);
      if (key?.startsWith(prefix)) localStorage.removeItem(key);
    }
    sessionStorage.removeItem(`${KEY_PREFIX}${id}`);
  }
}
