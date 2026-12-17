"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { ApiError, getAuthenticatedUserId } from "./api";
import {
  discardFormDraft,
  getFormDraft,
  saveFormDraft,
} from "./form-drafts";
import {
  cachePendingDraft,
  clearPendingDraft,
  readPendingDraft,
} from "./draft-cache";

export type AutoSaveStatus =
  | "loading"
  | "idle"
  | "pending"
  | "saving"
  | "saved"
  | "offline"
  | "retrying"
  | "failed"
  | "conflict";

type RecoveryDraft<T extends Record<string, unknown>> = {
  payload: T;
  version: number;
  updatedAt: string;
  source: "server" | "offline";
};

type UseAutoSaveDraftOptions<T extends Record<string, unknown>> = {
  formKey: string;
  entityId: string | null;
  value: T;
  enabled: boolean;
  onRestore: (payload: T) => void;
};

export function useAutoSaveDraft<T extends Record<string, unknown>>({
  formKey,
  entityId,
  value,
  enabled,
  onRestore,
}: UseAutoSaveDraftOptions<T>) {
  const serializedValue = JSON.stringify(value);
  const scopeKey = `${formKey}:${entityId ?? "none"}`;
  const latestValue = useRef(value);
  const latestSerializedValue = useRef(serializedValue);
  const savedSerializedValue = useRef("");
  const version = useRef(0);
  const initialized = useRef(false);
  const recoveryRef = useRef<RecoveryDraft<T> | null>(null);
  const onRestoreRef = useRef(onRestore);
  const retryTimer = useRef<ReturnType<typeof setTimeout> | null>(null);
  const debounceTimer = useRef<ReturnType<typeof setTimeout> | null>(null);
  const saving = useRef(false);
  const retryCount = useRef(0);
  const saveNowRef = useRef<() => Promise<void>>(async () => undefined);
  const [status, setStatus] = useState<AutoSaveStatus>("loading");
  const [recovery, setRecovery] = useState<RecoveryDraft<T> | null>(null);
  const [savedAt, setSavedAt] = useState("");
  const [justSaved, setJustSaved] = useState(false);
  const [failureMessage, setFailureMessage] = useState("");
  const [ready, setReady] = useState(false);

  useEffect(() => {
    latestValue.current = value;
    latestSerializedValue.current = serializedValue;
    onRestoreRef.current = onRestore;
    recoveryRef.current = recovery;
  }, [onRestore, recovery, serializedValue, value]);

  const loadDraft = useCallback(async () => {
    initialized.current = false;
    try {
      const { draft } = await getFormDraft<T>(formKey, entityId);
      const userId = getAuthenticatedUserId();
      const pending = userId
        ? await readPendingDraft<T>(userId, formKey, entityId)
        : null;
      const initialSerialized = latestSerializedValue.current;
      let loadedStatus: AutoSaveStatus = navigator.onLine ? "idle" : "offline";
      version.current = draft?.version ?? 0;
      savedSerializedValue.current = draft ? JSON.stringify(draft.payload) : initialSerialized;
      setSavedAt(draft?.updatedAt ?? "");
      setJustSaved(false);

      if (pending) {
        const alreadyPersisted = draft
          && pending.version + 1 === draft.version
          && JSON.stringify(pending.payload) === JSON.stringify(draft.payload);
        if (alreadyPersisted && userId) {
          await clearPendingDraft<T>(userId, formKey, entityId);
        } else {
          const recovered: RecoveryDraft<T> = {
            payload: pending.payload,
            version: draft?.version ?? pending.version,
            updatedAt: pending.updatedAt,
            source: "offline",
          };
          setRecovery(recovered);
          recoveryRef.current = recovered;
          if (pending.version !== (draft?.version ?? 0)) {
            loadedStatus = "conflict";
            setFailureMessage(
              "The server draft changed while this device was offline. Choose which version to keep.",
            );
          }
        }
      } else if (draft) {
        const recovered: RecoveryDraft<T> = {
          payload: draft.payload,
          version: draft.version,
          updatedAt: draft.updatedAt,
          source: "server",
        };
        setRecovery(recovered);
        recoveryRef.current = recovered;
      } else {
        setRecovery(null);
        recoveryRef.current = null;
      }
      initialized.current = true;
      setReady(true);
      if (loadedStatus !== "conflict") setFailureMessage("");
      setStatus(loadedStatus);
    } catch (cause) {
      const userId = getAuthenticatedUserId();
      let pending: Awaited<ReturnType<typeof readPendingDraft<T>>> = null;
      if (userId) {
        try {
          pending = await readPendingDraft<T>(userId, formKey, entityId);
        } catch (cacheError) {
          setFailureMessage(cacheError instanceof Error
            ? cacheError.message
            : "The encrypted offline draft could not be recovered.");
        }
      }
      savedSerializedValue.current = latestSerializedValue.current;
      version.current = pending?.version ?? 0;
      if (pending) {
        const recovered: RecoveryDraft<T> = {
          payload: pending.payload,
          version: pending.version,
          updatedAt: pending.updatedAt,
          source: "offline",
        };
        setRecovery(recovered);
        recoveryRef.current = recovered;
      } else {
        setRecovery(null);
        recoveryRef.current = null;
      }
      initialized.current = true;
      setReady(true);
      setFailureMessage(cause instanceof Error
        ? cause.message
        : "The saved draft could not be loaded.");
      setStatus(navigator.onLine ? "failed" : "offline");
    }
  }, [entityId, formKey]);

  useEffect(() => {
    if (!enabled) return;
    const timer = setTimeout(() => void loadDraft(), 0);
    return () => {
      clearTimeout(timer);
      if (debounceTimer.current) clearTimeout(debounceTimer.current);
      if (retryTimer.current) clearTimeout(retryTimer.current);
    };
  }, [enabled, loadDraft, scopeKey]);

  const saveNow = useCallback(async () => {
    if (!enabled || !initialized.current || recoveryRef.current || saving.current) return;
    const payload = latestValue.current;
    const serialized = latestSerializedValue.current;
    if (serialized === savedSerializedValue.current) return;

    const userId = getAuthenticatedUserId();
    let cached = false;
    if (userId) {
      try {
        await cachePendingDraft(userId, formKey, entityId, {
          payload,
          version: version.current,
          updatedAt: new Date().toISOString(),
        });
        cached = true;
      } catch {
        cached = false;
      }
    }

    if (!navigator.onLine) {
      setStatus("offline");
      setFailureMessage(cached
        ? ""
        : "Offline recovery could not be encrypted on this device.");
      return;
    }

    saving.current = true;
    setStatus("saving");
    setFailureMessage("");
    try {
      const saved = await saveFormDraft(formKey, entityId, version.current, payload);
      version.current = saved.version;
      savedSerializedValue.current = serialized;
      setSavedAt(saved.updatedAt);
      retryCount.current = 0;
      setJustSaved(true);
      setStatus("saved");
      if (userId) {
        try {
          await clearPendingDraft<T>(userId, formKey, entityId, serialized);
        } catch {
          setFailureMessage("The draft is saved, but its encrypted offline copy could not be cleared.");
        }
      }
      if (latestSerializedValue.current !== serialized) {
        setStatus("pending");
        debounceTimer.current = setTimeout(() => void saveNowRef.current(), 0);
      }
    } catch (cause) {
      const statusCode = cause instanceof ApiError ? cause.status : 0;
      setFailureMessage(cause instanceof Error ? cause.message : "The draft could not be saved.");
      if (statusCode === 409) {
        setStatus("conflict");
      } else if (statusCode >= 400 && statusCode < 500) {
        setStatus("failed");
      } else if (!navigator.onLine) {
        setStatus("offline");
      } else {
        setStatus("retrying");
        retryCount.current += 1;
        const delay = Math.min(30_000, 1_000 * 2 ** Math.min(retryCount.current - 1, 5));
        retryTimer.current = setTimeout(() => void saveNowRef.current(), delay);
      }
    } finally {
      saving.current = false;
    }
  }, [enabled, entityId, formKey]);

  useEffect(() => {
    saveNowRef.current = saveNow;
  }, [saveNow]);

  useEffect(() => {
    if (!enabled || !ready || !initialized.current || recovery || !serializedValue) return;
    if (serializedValue === savedSerializedValue.current) return;
    setStatus("pending");
    if (debounceTimer.current) clearTimeout(debounceTimer.current);
    debounceTimer.current = setTimeout(() => void saveNowRef.current(), 1_200);
    return () => {
      if (debounceTimer.current) clearTimeout(debounceTimer.current);
    };
  }, [enabled, ready, recovery, serializedValue]);

  useEffect(() => {
    const retryWhenOnline = () => {
      if (initialized.current && !recoveryRef.current) {
        void saveNowRef.current();
      } else if (enabled) {
        void loadDraft();
      }
    };
    window.addEventListener("online", retryWhenOnline);
    return () => window.removeEventListener("online", retryWhenOnline);
  }, [enabled, loadDraft]);

  const restore = useCallback(() => {
    if (!recovery) return;
    const restored = recovery.payload;
    version.current = recovery.version;
    savedSerializedValue.current = recovery.source === "server"
      ? JSON.stringify(restored)
      : savedSerializedValue.current;
    setRecovery(null);
    recoveryRef.current = null;
    onRestoreRef.current(restored);
    setStatus(recovery.source === "offline" ? "pending" : "saved");
    setFailureMessage("");
  }, [recovery]);

  const discard = useCallback(async () => {
    const draftVersion = recovery?.version ?? version.current;
    try {
      if (draftVersion > 0) {
        await discardFormDraft(formKey, entityId, draftVersion);
      }
      const userId = getAuthenticatedUserId();
      if (userId) await clearPendingDraft<T>(userId, formKey, entityId);
      setRecovery(null);
      recoveryRef.current = null;
      savedSerializedValue.current = latestSerializedValue.current;
      version.current = 0;
      setSavedAt("");
      setJustSaved(false);
      setStatus("idle");
      setFailureMessage("");
    } catch (cause) {
      setFailureMessage(cause instanceof Error ? cause.message : "The draft could not be discarded.");
      setStatus(cause instanceof ApiError && cause.status === 409 ? "conflict" : "failed");
    }
  }, [entityId, formKey, recovery]);

  const markClean = useCallback((nextValue: T) => {
    const nextSerialized = JSON.stringify(nextValue);
    latestValue.current = nextValue;
    latestSerializedValue.current = nextSerialized;
    savedSerializedValue.current = nextSerialized;
  }, []);

  useEffect(() => {
    if (!justSaved) return;
    const timer = setTimeout(() => setJustSaved(false), 60_000);
    return () => clearTimeout(timer);
  }, [justSaved]);

  const retry = useCallback(async () => {
    if (
      status === "failed"
      && initialized.current
      && latestSerializedValue.current !== savedSerializedValue.current
    ) {
      setStatus("pending");
      await saveNow();
      return;
    }
    setStatus("loading");
    await loadDraft();
  }, [loadDraft, saveNow, status]);

  useEffect(() => {
    if (
      !["pending", "saving", "offline", "retrying", "failed", "conflict"].includes(status)
      || latestSerializedValue.current === savedSerializedValue.current
    ) return;
    const warnBeforeLeaving = (event: BeforeUnloadEvent) => {
      event.preventDefault();
      event.returnValue = "";
    };
    window.addEventListener("beforeunload", warnBeforeLeaving);
    return () => window.removeEventListener("beforeunload", warnBeforeLeaving);
  }, [status]);

  return {
    status,
    savedAt,
    justSaved,
    failureMessage,
    hasRecovery: Boolean(recovery),
    recoveryUpdatedAt: recovery?.updatedAt ?? "",
    recoverySource: recovery?.source ?? null,
    saveNow,
    restore,
    discard,
    markClean,
    retry,
  };
}
