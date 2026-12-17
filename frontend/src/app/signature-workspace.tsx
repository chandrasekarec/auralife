"use client";

import { useCallback, useEffect, useRef, useState, type FormEvent } from "react";
import { adminDownload, adminRequest } from "../lib/api";
import styles from "./signature-workspace.module.css";

type Role = "CUSTOMER" | "HEALER" | "LEAD_PRACTITIONER" | "ADMIN";
type Language = "EN" | "TA" | "HI";

type SignatureItem = {
  id: string;
  documentId: string;
  documentType: string;
  documentTitle: string;
  documentVersion: string;
  signerFullName: string;
  signerRole: string;
  status: "PENDING" | "SIGNED" | "REJECTED" | "EXPIRED";
  requestedAt: string;
  expiresAt: string;
  signedAt?: string;
  customerId?: string;
  caseEpisodeId?: string;
  verificationReference?: string;
  verificationStatus?: string;
};

type SignaturePreview = {
  id: string;
  documentType: string;
  documentTitle: string;
  documentVersion: string;
  signerFullName: string;
  status: string;
  customerName?: string;
  customerId?: string;
  documentPayload: Record<string, unknown>;
  consent: {
    title?: string;
    version?: string;
    description?: string;
    body?: string;
  };
  allowedCaptureMethods: string[];
  requireConsent: boolean;
};

const copy: Record<Language, Record<string, string>> = {
  EN: {
    title: "Digital Signature & Electronic Consent",
    pending: "Awaiting signature", completed: "Completed", rejected: "Rejected",
    expired: "Expired", filters: "Filters", documentType: "Document type",
    signer: "Signer", customer: "Customer", case: "Case", from: "From", to: "To",
    status: "Status", preview: "Preview & sign", sign: "Sign document",
    cancel: "Cancel", clear: "Clear", typed: "Type full name",
    drawn: "Draw signature", consent: "I have reviewed and explicitly consent.",
    legal: "Basic electronic signature. This does not by itself constitute a certified digital signature.",
    history: "Signature history", noItems: "No signature requests match these filters.",
    download: "Download signed PDF", verification: "Verification",
  },
  TA: {
    title: "டிஜிட்டல் கையொப்பம் மற்றும் மின்னணு ஒப்புதல்",
    pending: "கையொப்பம் நிலுவையில்", completed: "நிறைவு", rejected: "நிராகரிப்பு",
    expired: "காலாவதியானது", filters: "வடிகட்டிகள்", documentType: "ஆவண வகை",
    signer: "கையொப்பமிடுபவர்", customer: "வாடிக்கையாளர்", case: "வழக்கு",
    from: "இருந்து", to: "வரை", status: "நிலை", preview: "முன்னோட்டம் மற்றும் கையொப்பம்",
    sign: "ஆவணத்தில் கையொப்பமிடு", cancel: "ரத்துசெய்", clear: "அழி",
    typed: "முழு பெயரைத் தட்டச்சு செய்", drawn: "கையொப்பம் வரையவும்",
    consent: "நான் முழுமையாகப் பார்த்து வெளிப்படையாக ஒப்புக்கொள்கிறேன்.",
    legal: "இது அடிப்படை மின்னணு கையொப்பம்; சான்றளிக்கப்பட்ட டிஜிட்டல் கையொப்பம் அல்ல.",
    history: "கையொப்ப வரலாறு", noItems: "பொருந்தும் கோரிக்கைகள் இல்லை.",
    download: "கையொப்பமிட்ட PDF பதிவிறக்கு", verification: "சரிபார்ப்பு",
  },
  HI: {
    title: "डिजिटल हस्ताक्षर और इलेक्ट्रॉनिक सहमति",
    pending: "हस्ताक्षर लंबित", completed: "पूर्ण", rejected: "अस्वीकृत",
    expired: "समाप्त", filters: "फ़िल्टर", documentType: "दस्तावेज़ प्रकार",
    signer: "हस्ताक्षरकर्ता", customer: "ग्राहक", case: "केस", from: "से", to: "तक",
    status: "स्थिति", preview: "पूर्वावलोकन और हस्ताक्षर", sign: "दस्तावेज़ पर हस्ताक्षर",
    cancel: "रद्द करें", clear: "साफ़ करें", typed: "पूरा नाम लिखें",
    drawn: "हस्ताक्षर बनाएं", consent: "मैंने पूर्ण पाठ देखा है और स्पष्ट सहमति देता/देती हूँ.",
    legal: "यह बुनियादी इलेक्ट्रॉनिक हस्ताक्षर है; प्रमाणित डिजिटल हस्ताक्षर नहीं।",
    history: "हस्ताक्षर इतिहास", noItems: "कोई अनुरोध नहीं मिला।",
    download: "हस्ताक्षरित PDF डाउनलोड करें", verification: "सत्यापन",
  },
};

function rolePath(role: Role): string {
  if (role === "LEAD_PRACTITIONER") return "lead";
  return role.toLowerCase();
}

export function SignatureWorkspace({ role }: { role: Role }) {
  const [language, setLanguage] = useState<Language>("EN");
  const [data, setData] = useState<{ items: SignatureItem[]; pending: number; completed: number; rejected: number; expired: number } | null>(null);
  const [preview, setPreview] = useState<SignaturePreview | null>(null);
  const [capture, setCapture] = useState<"DRAWN" | "TYPED">("DRAWN");
  const [typedName, setTypedName] = useState("");
  const [consent, setConsent] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [busy, setBusy] = useState(false);
  const [filters, setFilters] = useState({
    customerId: "", caseId: "", documentType: "", signer: "", from: "", to: "", status: "",
  });
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const drawingRef = useRef(false);
  const dirtyRef = useRef(false);
  const t = copy[language];

  const load = useCallback(async () => {
    setError("");
    try {
      const params = new URLSearchParams();
      Object.entries(filters).forEach(([key, value]) => {
        if (value) params.set(key, value);
      });
      const suffix = params.size ? `?${params.toString()}` : "";
      setData(await adminRequest(`/${rolePath(role)}/signatures/dashboard${suffix}`));
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Signature data could not be loaded.");
    }
  }, [filters, role]);

  useEffect(() => {
    const timeout = window.setTimeout(() => { void load(); }, 0);
    return () => window.clearTimeout(timeout);
  }, [load]);

  async function openPreview(requestId: string) {
    setBusy(true);
    setError("");
    try {
      setPreview(await adminRequest<SignaturePreview>(
        `/${rolePath(role)}/signatures/${requestId}/preview`
      ));
      setConsent(false);
      setTypedName("");
      setCapture("DRAWN");
      clearCanvas();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The document preview could not be opened.");
    } finally {
      setBusy(false);
    }
  }

  function point(event: React.PointerEvent<HTMLCanvasElement>) {
    const canvas = canvasRef.current;
    if (!canvas) return { x: 0, y: 0 };
    const rect = canvas.getBoundingClientRect();
    return {
      x: (event.clientX - rect.left) * (canvas.width / rect.width),
      y: (event.clientY - rect.top) * (canvas.height / rect.height),
    };
  }

  function startDraw(event: React.PointerEvent<HTMLCanvasElement>) {
    const canvas = canvasRef.current;
    if (!canvas) return;
    canvas.setPointerCapture(event.pointerId);
    drawingRef.current = true;
    dirtyRef.current = true;
    const context = canvas.getContext("2d");
    const current = point(event);
    context?.beginPath();
    context?.moveTo(current.x, current.y);
  }

  function draw(event: React.PointerEvent<HTMLCanvasElement>) {
    if (!drawingRef.current) return;
    const context = canvasRef.current?.getContext("2d");
    const current = point(event);
    context?.lineTo(current.x, current.y);
    context?.stroke();
  }

  function endDraw() {
    drawingRef.current = false;
  }

  function clearCanvas() {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const context = canvas.getContext("2d");
    context?.clearRect(0, 0, canvas.width, canvas.height);
    dirtyRef.current = false;
  }

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (!preview) return;
    if (preview.requireConsent && !consent) {
      setError("Explicit consent confirmation is required.");
      return;
    }
    const canvas = canvasRef.current;
    const signatureData = capture === "DRAWN"
      ? canvas?.toDataURL("image/png")
      : typedName.trim();
    if (capture === "DRAWN" && (!dirtyRef.current || !signatureData)) {
      setError("Draw your signature before submitting.");
      return;
    }
    if (capture === "TYPED" && !typedName.trim()) {
      setError("Type your full name.");
      return;
    }
    setBusy(true);
    setError("");
    setNotice("");
    try {
      const result = await adminRequest<{ verificationReference: string }>(
        `/${rolePath(role)}/signatures/${preview.id}/sign`,
        {
          method: "POST",
          body: JSON.stringify({
            signatureMode: capture,
            signatureData,
            consentAccepted: consent,
            authenticationMethod: "JWT_SESSION",
          }),
        }
      );
      setNotice(`${t.verification}: ${result.verificationReference}`);
      setPreview(null);
      await load();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The signature could not be submitted.");
    } finally {
      setBusy(false);
    }
  }

  async function download(requestId: string) {
    setError("");
    try {
      await adminDownload(
        `/${rolePath(role)}/signatures/${requestId}/download`,
        `auralife-signature-${requestId}.pdf`
      );
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The signed PDF could not be downloaded.");
    }
  }

  return (
    <section className={styles.workspace}>
      <header className={styles.header}>
        <div>
          <span className={styles.eyebrow}>AuraLife Secure Signing</span>
          <h1>{t.title}</h1>
        </div>
        <select value={language} onChange={(event) => setLanguage(event.target.value as Language)} aria-label="Language">
          <option value="EN">English</option>
          <option value="TA">தமிழ்</option>
          <option value="HI">हिन्दी</option>
        </select>
      </header>

      <div className={styles.metrics}>
        <article><strong>{data?.pending ?? 0}</strong><span>{t.pending}</span></article>
        <article><strong>{data?.completed ?? 0}</strong><span>{t.completed}</span></article>
        <article><strong>{data?.rejected ?? 0}</strong><span>{t.rejected}</span></article>
        <article><strong>{data?.expired ?? 0}</strong><span>{t.expired}</span></article>
      </div>

      <details className={styles.filters} open>
        <summary>{t.filters}</summary>
        <div className={styles.filterGrid}>
          <label>{t.documentType}<input value={filters.documentType} onChange={(event) => setFilters({ ...filters, documentType: event.target.value })} /></label>
          <label>{t.signer}<input value={filters.signer} onChange={(event) => setFilters({ ...filters, signer: event.target.value })} /></label>
          <label>{t.customer}<input value={filters.customerId} onChange={(event) => setFilters({ ...filters, customerId: event.target.value })} /></label>
          <label>{t.case}<input value={filters.caseId} onChange={(event) => setFilters({ ...filters, caseId: event.target.value })} /></label>
          <label>{t.from}<input type="date" value={filters.from} onChange={(event) => setFilters({ ...filters, from: event.target.value })} /></label>
          <label>{t.to}<input type="date" value={filters.to} onChange={(event) => setFilters({ ...filters, to: event.target.value })} /></label>
          <label>{t.status}<select value={filters.status} onChange={(event) => setFilters({ ...filters, status: event.target.value })}><option value="">All</option><option>PENDING</option><option>SIGNED</option><option>REJECTED</option><option>EXPIRED</option></select></label>
        </div>
      </details>

      {error && <p className={styles.error}>{error}</p>}
      {notice && <p className={styles.notice}>{notice}</p>}

      <div className={styles.tableWrap}>
        <table>
          <thead><tr><th>{t.documentType}</th><th>{t.signer}</th><th>{t.status}</th><th>{t.verification}</th><th /></tr></thead>
          <tbody>
            {(data?.items ?? []).map((item) => (
              <tr key={item.id}>
                <td><strong>{item.documentTitle}</strong><small>{item.documentVersion}</small></td>
                <td>{item.signerFullName}<small>{item.signerRole}</small></td>
                <td><span className={styles.status}>{item.status}</span></td>
                <td>{item.verificationReference ?? "—"}<small>{item.verificationStatus ?? ""}</small></td>
                <td>
                  {item.status === "PENDING"
                    ? <button onClick={() => void openPreview(item.id)}>{t.preview}</button>
                    : item.status === "SIGNED"
                      ? <button onClick={() => void download(item.id)}>{t.download}</button>
                      : null}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
        {!data?.items.length && <p className={styles.empty}>{t.noItems}</p>}
      </div>

      {preview && (
        <div className={styles.modal} role="dialog" aria-modal="true">
          <form className={styles.dialog} onSubmit={submit}>
            <div className={styles.dialogHeader}>
              <div><span>{t.preview}</span><h2>{preview.documentTitle}</h2></div>
              <button type="button" onClick={() => setPreview(null)}>{t.cancel}</button>
            </div>
            <div className={styles.preview}>
              <h3>{preview.consent.title ?? preview.documentTitle}</h3>
              <p>{preview.consent.description}</p>
              <article>{preview.consent.body ?? "No consent text is available."}</article>
              <dl>
                <div><dt>Customer name</dt><dd>{preview.customerName ?? preview.signerFullName}</dd></div>
                <div><dt>Customer ID</dt><dd>{preview.customerId ?? "—"}</dd></div>
                <div><dt>Document version</dt><dd>{preview.documentVersion}</dd></div>
              </dl>
            </div>
            <div className={styles.capture}>
              <div className={styles.captureTabs}>
                <button type="button" className={capture === "DRAWN" ? styles.active : ""} onClick={() => setCapture("DRAWN")}>{t.drawn}</button>
                <button type="button" className={capture === "TYPED" ? styles.active : ""} onClick={() => setCapture("TYPED")}>{t.typed}</button>
              </div>
              {capture === "DRAWN"
                ? <div><canvas ref={canvasRef} width={680} height={220} onPointerDown={startDraw} onPointerMove={draw} onPointerUp={endDraw} onPointerCancel={endDraw} /><button type="button" onClick={clearCanvas}>{t.clear}</button></div>
                : <label>{t.typed}<input value={typedName} onChange={(event) => setTypedName(event.target.value)} autoComplete="name" /></label>}
            </div>
            {preview.requireConsent && <label className={styles.consent}><input type="checkbox" checked={consent} onChange={(event) => setConsent(event.target.checked)} /> {t.consent}</label>}
            <p className={styles.legal}>{t.legal}</p>
            <div className={styles.actions}>
              <button type="button" onClick={() => setPreview(null)}>{t.cancel}</button>
              <button type="submit" disabled={busy}>{t.sign}</button>
            </div>
          </form>
        </div>
      )}
    </section>
  );
}
