"use client";

import { formatDateTimeInIndia } from "../lib/time";
import type { AutoSaveStatus } from "../lib/use-auto-save-draft";
import styles from "./auto-save-draft-controls.module.css";

type DraftControls = {
  status: AutoSaveStatus;
  savedAt: string;
  justSaved: boolean;
  failureMessage: string;
  hasRecovery: boolean;
  recoveryUpdatedAt: string;
  recoverySource: "server" | "offline" | null;
  saveNow: () => Promise<void>;
  restore: () => void;
  discard: () => Promise<void>;
  retry: () => Promise<void>;
};

const statusLabels: Record<AutoSaveStatus, string> = {
  loading: "Loading draft…",
  idle: "Auto save ready",
  pending: "Unsaved changes",
  saving: "Saving…",
  saved: "Saved",
  offline: "Offline – Changes pending",
  retrying: "Save failed – Retrying…",
  failed: "Save failed",
  conflict: "Draft conflict",
};

export function AutoSaveDraftControls({ draft }: { draft: DraftControls }) {
  const statusText = draft.status === "saved" && draft.justSaved
    ? "Saved just now"
    : draft.status === "saved" && draft.savedAt
      ? `Saved at ${formatDateTimeInIndia(draft.savedAt)}`
      : statusLabels[draft.status];

  return (
    <div className={styles.wrapper}>
      <div className={styles.statusRow} role="status" aria-live="polite">
        <span className={draft.status === "failed" || draft.status === "conflict"
          ? styles.error
          : styles.status}>{statusText}</span>
        {draft.status === "saved" && !draft.savedAt && <span className={styles.status}>just now</span>}
        {!draft.hasRecovery && (
          <button
            className={styles.button}
            type="button"
            onClick={() => void (
              draft.status === "failed" || draft.status === "conflict"
                ? draft.retry()
                : draft.saveNow()
            )}
            disabled={["loading", "saving", "retrying", "offline"].includes(draft.status)}
          >
            {draft.status === "failed"
              ? "Retry save"
              : draft.status === "conflict"
                ? "Reload latest draft"
                : "Save draft"}
          </button>
        )}
      </div>
      {draft.failureMessage && (
        <p className={styles.message} role="alert">{draft.failureMessage}</p>
      )}
      {draft.hasRecovery && (
        <div className={styles.recovery} role="group" aria-label="Recover saved draft">
          <p>
            {draft.status === "conflict"
              ? "A server draft and this device's offline draft differ."
              : draft.recoverySource === "offline"
                ? "Unsaved encrypted changes are available on this device."
                : "A saved draft is available"}
            {draft.recoveryUpdatedAt
              ? ` · ${formatDateTimeInIndia(draft.recoveryUpdatedAt)}`
              : ""}
          </p>
          <div className={styles.actions}>
            {draft.status === "conflict" && (
              <button type="button" className={styles.secondary} onClick={() => void draft.retry()}>
                Reload latest draft
              </button>
            )}
            <button type="button" className={styles.button} onClick={draft.restore}>
              {draft.status === "conflict" ? "Use this version" : "Continue editing"}
            </button>
            <button type="button" className={styles.secondary} onClick={() => void draft.discard()}>
              Discard draft
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
