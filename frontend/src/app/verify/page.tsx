"use client";

import { useState } from "react";
import { verifySignature } from "../../lib/api";

export default function VerificationPage() {
  const [reference, setReference] = useState("");
  const [result, setResult] = useState<Record<string, unknown> | null>(null);
  const [error, setError] = useState("");

  async function verify() {
    setError("");
    setResult(null);
    try {
      setResult(await verifySignature(reference.trim()));
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Verification failed.");
    }
  }

  return (
    <main style={{ maxWidth: 760, margin: "0 auto", padding: "48px 20px" }}>
      <h1>Signature verification</h1>
      <p>Enter the verification reference shown on the finalized AuraLife PDF.</p>
      <form onSubmit={(event) => { event.preventDefault(); void verify(); }}>
        <input value={reference} onChange={(event) => setReference(event.target.value)} placeholder="SIG-..." required />
        <button type="submit">Verify</button>
      </form>
      {error && <p role="alert">{error}</p>}
      {result && <section>
        <h2>{String(result.status)}</h2>
        <p><strong>Document:</strong> {String(result.documentTitle ?? "—")}</p>
        <p><strong>Version:</strong> {String(result.documentVersion ?? "—")}</p>
        <p><strong>Signer:</strong> {String(result.signerName ?? "—")}</p>
        <p><strong>Designation:</strong> {String(result.signerDesignation ?? "—")}</p>
        <p><strong>Signed:</strong> {String(result.signedAt ?? "—")} ({String(result.timezone ?? "Asia/Kolkata")})</p>
        <p><strong>Integrity:</strong> {result.integrityVerified ? "Verified" : "Failed"}</p>
      </section>}
    </main>
  );
}
