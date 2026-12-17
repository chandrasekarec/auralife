"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { useRouter } from "next/navigation";
import { adminRequest, downloadVoiceFeedback, getAuthenticatedRoles, getAuthenticatedUserId, initializeAuthSession, uploadVoiceFeedback, type VoiceFeedbackScope } from "../../lib/api";
import { formatDateTimeInIndia } from "../../lib/time";

type FeedbackSession = { session_id: string; session_number: number | null; case_episode_id: string; case_ref: string; booking_reference: string; completed_at: string; healer_name: string | null };
type FeedbackRecord = { id: string; customer_id: string; case_ref: string; appointment_id: string | null; healer_id: string | null; therapy_session_id: string; checkpoint_session: number | null; language: string; transcript_original: string | null; transcript_corrected: string | null; correction_version: number; transcription_status: string; transcription_attempts: number; transcription_error: string | null; recording_duration_seconds: number | null; audio_available: boolean; submitted_by_user_id: string | null; submitted_by_role: string; submitted_at: string; healer_name: string | null };
type VoiceFeedbackDraft = { userId: string; sessionId: string; language: string; durationSeconds: number; idempotencyKey: string; audio: Blob; savedAt: number };
const VOICE_DRAFT_DATABASE = "auralife-voice-feedback";
const VOICE_DRAFT_STORE = "drafts";

function openVoiceDraftDatabase(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const request = indexedDB.open(VOICE_DRAFT_DATABASE, 1);
    request.onupgradeneeded = () => {
      request.result.createObjectStore(VOICE_DRAFT_STORE, { keyPath: "userId" });
    };
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error ?? new Error("Local audio recovery storage could not be opened."));
  });
}

async function saveVoiceFeedbackDraft(draft: VoiceFeedbackDraft) {
  const database = await openVoiceDraftDatabase();
  await new Promise<void>((resolve, reject) => {
    const transaction = database.transaction(VOICE_DRAFT_STORE, "readwrite");
    transaction.objectStore(VOICE_DRAFT_STORE).put(draft);
    transaction.oncomplete = () => resolve();
    transaction.onerror = () => reject(transaction.error ?? new Error("The audio recovery copy could not be saved."));
    transaction.onabort = () => reject(transaction.error ?? new Error("The audio recovery copy could not be saved."));
  }).finally(() => database.close());
}

async function loadVoiceFeedbackDraft(userId: string): Promise<VoiceFeedbackDraft | undefined> {
  const database = await openVoiceDraftDatabase();
  return new Promise((resolve, reject) => {
    const transaction = database.transaction(VOICE_DRAFT_STORE, "readonly");
    const request = transaction.objectStore(VOICE_DRAFT_STORE).get(userId);
    request.onsuccess = () => resolve(request.result as VoiceFeedbackDraft | undefined);
    request.onerror = () => reject(request.error ?? new Error("The saved audio recovery copy could not be loaded."));
    transaction.oncomplete = () => database.close();
    transaction.onerror = () => {
      database.close();
      reject(transaction.error ?? new Error("The saved audio recovery copy could not be loaded."));
    };
  });
}

async function removeVoiceFeedbackDraft(userId: string) {
  const database = await openVoiceDraftDatabase();
  await new Promise<void>((resolve, reject) => {
    const transaction = database.transaction(VOICE_DRAFT_STORE, "readwrite");
    transaction.objectStore(VOICE_DRAFT_STORE).delete(userId);
    transaction.oncomplete = () => resolve();
    transaction.onerror = () => reject(transaction.error ?? new Error("The local audio recovery copy could not be removed."));
    transaction.onabort = () => reject(transaction.error ?? new Error("The local audio recovery copy could not be removed."));
  }).finally(() => database.close());
}

export default function VoiceFeedbackPage() {
  const router = useRouter();
  const mediaRef = useRef<MediaRecorder | null>(null);
  const streamRef = useRef<MediaStream | null>(null);
  const chunksRef = useRef<Blob[]>([]);
  const intervalRef = useRef<ReturnType<typeof setInterval> | null>(null);
  const requestKeyRef = useRef("");
  const recordingSecondsRef = useRef(0);
  const [sessions, setSessions] = useState<FeedbackSession[]>([]);
  const [records, setRecords] = useState<FeedbackRecord[]>([]);
  const [scope, setScope] = useState<VoiceFeedbackScope>("customer");
  const [authorized, setAuthorized] = useState(false);
  const [actorUserId, setActorUserId] = useState("");
  const [sessionId, setSessionId] = useState("");
  const [language, setLanguage] = useState("EN");
  const [consent, setConsent] = useState(false);
  const [microphonePermission, setMicrophonePermission] = useState("Not requested");
  const [recording, setRecording] = useState<"idle" | "recording" | "paused" | "stopped">("idle");
  const [seconds, setSeconds] = useState(0);
  const [audio, setAudio] = useState<Blob | null>(null);
  const [audioUrl, setAudioUrl] = useState("");
  const [playingRecord, setPlayingRecord] = useState("");
  const [busy, setBusy] = useState(false);
  const [uploadProgress, setUploadProgress] = useState(0);
  const [localDraftStatus, setLocalDraftStatus] = useState("");
  const [notice, setNotice] = useState("");
  const [error, setError] = useState("");
  const [search, setSearch] = useState("");
  const [languageFilter, setLanguageFilter] = useState("");
  const [statusFilter, setStatusFilter] = useState("");
  const [editingId, setEditingId] = useState("");
  const [editText, setEditText] = useState("");
  const [editReason, setEditReason] = useState("");

  const fetchHistory = useCallback(async () => {
    const [sessionRows, recordRows] = await Promise.all([
      scope === "customer"
        ? adminRequest<FeedbackSession[]>(`/${scope}/voice-feedback/sessions`)
        : Promise.resolve([] as FeedbackSession[]),
      adminRequest<FeedbackRecord[]>(`/${scope}/voice-feedback`),
    ]);
    return [sessionRows, recordRows] as const;
  }, [scope]);

  const load = useCallback(async () => {
    try {
      const [sessionRows, recordRows] = await fetchHistory();
      setSessions(sessionRows); setRecords(recordRows);
    } catch (cause) { setError(cause instanceof Error ? cause.message : "Feedback history could not be loaded."); }
  }, [fetchHistory]);

  useEffect(() => {
    let active = true;
    void initializeAuthSession().then((authenticated) => {
      if (!active) return;
      const roles = getAuthenticatedRoles();
      const allowedScope: VoiceFeedbackScope | undefined = roles.includes("CUSTOMER")
        ? "customer"
        : roles.includes("HEALER") ? "healer"
        : roles.includes("LEAD_PRACTITIONER") ? "lead" : undefined;
      if (!authenticated || !allowedScope) router.replace("/login");
      else { setScope(allowedScope); setActorUserId(getAuthenticatedUserId() ?? ""); setAuthorized(true); }
    });
    return () => {
      active = false;
      if (intervalRef.current) clearInterval(intervalRef.current);
      streamRef.current?.getTracks().forEach((track) => track.stop());
    };
  }, [router]);

  useEffect(() => {
    if (!authorized) return;
    let active = true;
    void fetchHistory().then(([sessionRows, recordRows]) => {
      if (active) { setSessions(sessionRows); setRecords(recordRows); }
    }).catch((cause) => {
      if (active) setError(cause instanceof Error ? cause.message : "Feedback history could not be loaded.");
    });
    return () => { active = false; };
  }, [authorized, fetchHistory]);

  useEffect(() => {
    if (!authorized || !actorUserId || scope !== "customer") return;
    let active = true;
    void loadVoiceFeedbackDraft(actorUserId).then((draft) => {
      if (!active || !draft) return;
      requestKeyRef.current = draft.idempotencyKey;
      setSessionId(draft.sessionId);
      setLanguage(draft.language);
      setConsent(false);
      setSeconds(draft.durationSeconds);
      recordingSecondsRef.current = draft.durationSeconds;
      setAudio(draft.audio);
      setAudioUrl(URL.createObjectURL(draft.audio));
      setRecording("stopped");
      setLocalDraftStatus("A recovery copy is saved on this device until submission succeeds or you delete it.");
      setNotice("Your unsent recording was restored. Review it, confirm consent, and retry submission.");
    }).catch((cause) => {
      if (active) setError(cause instanceof Error ? cause.message : "The saved recording could not be restored.");
    });
    return () => { active = false; };
  }, [authorized, actorUserId, scope]);

  useEffect(() => {
    if (!records.some((record) => ["PENDING", "PROCESSING"].includes(record.transcription_status))) return;
    const timer = setInterval(() => void load(), 5000);
    return () => clearInterval(timer);
  }, [records, load]);

  useEffect(() => () => {
    if (playingRecord) URL.revokeObjectURL(playingRecord);
  }, [playingRecord]);

  function resetRecording() {
    if (mediaRef.current && mediaRef.current.state !== "inactive") mediaRef.current.stop();
    streamRef.current?.getTracks().forEach((track) => track.stop());
    streamRef.current = null; mediaRef.current = null; chunksRef.current = [];
    if (intervalRef.current) clearInterval(intervalRef.current);
    if (audioUrl) URL.revokeObjectURL(audioUrl);
    setAudio(null); setAudioUrl(""); setSeconds(0); recordingSecondsRef.current = 0;
    setRecording("idle"); requestKeyRef.current = ""; setLocalDraftStatus("");
    if (actorUserId) {
      void removeVoiceFeedbackDraft(actorUserId).catch((cause) => {
        setError(cause instanceof Error ? cause.message : "The local recording could not be removed.");
      });
    }
  }

  async function startRecording() {
    setError(""); setNotice("");
    if (!consent) {
      setError("Give consent before enabling the microphone and starting a recording.");
      return;
    }
    if (!sessionId) {
      setError("Choose a completed session before recording feedback.");
      return;
    }
    if (!navigator.mediaDevices?.getUserMedia || typeof MediaRecorder === "undefined") {
      setError("This browser cannot record audio. Try a current version of Chrome, Safari or Firefox."); return;
    }
    setMicrophonePermission("Requesting permission…");
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      setMicrophonePermission("Granted");
      streamRef.current = stream; chunksRef.current = [];
      const mimeType = ["audio/webm;codecs=opus", "audio/webm", "audio/mp4", "audio/ogg"].find((type) => MediaRecorder.isTypeSupported(type));
      const recorder = new MediaRecorder(stream, mimeType ? { mimeType } : undefined);
      mediaRef.current = recorder;
      recorder.ondataavailable = (event) => { if (event.data.size) chunksRef.current.push(event.data); };
      recorder.onstop = () => {
        if (intervalRef.current) clearInterval(intervalRef.current);
        const result = new Blob(chunksRef.current, { type: recorder.mimeType || "audio/webm" });
        setAudio(result); setAudioUrl(URL.createObjectURL(result)); setRecording("stopped");
        stream.getTracks().forEach((track) => track.stop());
        if (actorUserId && sessionId) {
          setLocalDraftStatus("Saving a recovery copy to this browser…");
          if (!requestKeyRef.current) requestKeyRef.current = crypto.randomUUID();
          const draft: VoiceFeedbackDraft = {
            userId: actorUserId,
            sessionId,
            language,
            durationSeconds: recordingSecondsRef.current,
            idempotencyKey: requestKeyRef.current,
            audio: result,
            savedAt: Date.now(),
          };
          void saveVoiceFeedbackDraft(draft).then(() => {
            setLocalDraftStatus("A recovery copy is saved on this device until submission succeeds or you delete it.");
          }).catch((cause) => {
            setLocalDraftStatus("This recording is only in the current page; keep it open until upload succeeds.");
            setError(cause instanceof Error ? cause.message : "A local recovery copy could not be saved.");
          });
        }
      };
      recorder.start(1000); setRecording("recording");
      intervalRef.current = setInterval(() => {
        if (recorder.state !== "recording") return;
        setSeconds((value) => {
          if (value >= 599) {
            recordingSecondsRef.current = 600;
            recorder.stop();
            return 600;
          }
          recordingSecondsRef.current = value + 1;
          return recordingSecondsRef.current;
        });
      }, 1000);
    } catch (cause) {
      setMicrophonePermission("Denied");
      setError(cause instanceof DOMException && cause.name === "NotFoundError"
        ? "No microphone was found. Connect a microphone and try again."
        : "Microphone permission was denied or unavailable. Allow microphone access in your browser or device settings, then try again.");
    }
  }

  function pauseRecording() { if (mediaRef.current?.state === "recording") { mediaRef.current.pause(); setRecording("paused"); } }
  function resumeRecording() { if (mediaRef.current?.state === "paused") { mediaRef.current.resume(); setRecording("recording"); } }
  function stopRecording() { if (mediaRef.current && mediaRef.current.state !== "inactive") mediaRef.current.stop(); if (intervalRef.current) clearInterval(intervalRef.current); }
  function reRecord() { resetRecording(); void startRecording(); }

  async function submit() {
    if (!audio || !sessionId || !consent) return;
    setBusy(true); setError(""); setNotice("");
    if (!requestKeyRef.current) requestKeyRef.current = crypto.randomUUID();
    try {
      await saveVoiceFeedbackDraft({
        userId: actorUserId,
        sessionId,
        language,
        durationSeconds: seconds,
        idempotencyKey: requestKeyRef.current,
        audio,
        savedAt: Date.now(),
      });
      setLocalDraftStatus("A recovery copy is saved on this device until submission succeeds or you delete it.");
    } catch (cause) {
      setLocalDraftStatus("This recording is only in the current page; keep it open until upload succeeds.");
      setError(cause instanceof Error ? cause.message : "A local recovery copy could not be saved.");
    }
    const form = new FormData();
    form.append("caseEpisodeId", sessions.find((item) => item.session_id === sessionId)?.case_episode_id || "");
    form.append("therapySessionId", sessionId); form.append("language", language); form.append("consentAccepted", "true");
    form.append("durationSeconds", String(seconds));
    const extension = audio.type.includes("mp4") ? "mp4" : audio.type.includes("ogg") ? "ogg" : audio.type.includes("mpeg") ? "mp3" : "webm";
    form.append("audio", audio, `voice-feedback.${extension}`);
    try {
      await uploadVoiceFeedback(form, requestKeyRef.current, scope, setUploadProgress);
      setNotice("Your feedback was submitted securely. Transcription availability depends on the configured service; your original recording remains available.");
      requestKeyRef.current = ""; setConsent(false); resetRecording(); await load();
    } catch (cause) { setError(cause instanceof Error ? cause.message : "Upload failed. Your recording is still here; retry when connected."); }
    finally { setBusy(false); }
  }

  async function retry(id: string) {
    try { await adminRequest(`/${scope}/voice-feedback/${id}/retry`, { method: "POST" }); setNotice("A transcription retry has been queued."); await load(); }
    catch (cause) { setError(cause instanceof Error ? cause.message : "The transcription could not be retried."); }
  }

  async function playExisting(id: string) {
    try {
      const blob = await downloadVoiceFeedback(`/api/v1/${scope}/voice-feedback/${id}/audio`);
      if (playingRecord) URL.revokeObjectURL(playingRecord);
      const url = URL.createObjectURL(blob); setPlayingRecord(url);
    } catch (cause) { setError(cause instanceof Error ? cause.message : "The recording could not be played."); }
  }

  async function downloadExisting(id: string) {
    try {
      const blob = await downloadVoiceFeedback(`/api/v1/${scope}/voice-feedback/${id}/audio`);
      const url = URL.createObjectURL(blob);
      const link = document.createElement("a");
      link.href = url; link.download = `voice-feedback-${id}`;
      link.click(); URL.revokeObjectURL(url);
    } catch (cause) { setError(cause instanceof Error ? cause.message : "The recording could not be downloaded."); }
  }

  async function saveTranscription(record: FeedbackRecord) {
    if (!editText.trim() || !editReason.trim()) return;
    try {
      await adminRequest(`/${scope}/voice-feedback/${record.id}/transcription`, {
        method: "PATCH",
        body: JSON.stringify({
          feedbackType: "VOICE",
          correction: editText,
          reason: editReason,
          expectedVersion: record.correction_version,
        }),
      });
      setEditingId(""); setEditReason(""); setNotice("The editable transcription was saved. The original audio and transcription are unchanged.");
      await load();
    } catch (cause) { setError(cause instanceof Error ? cause.message : "The transcription edit could not be saved."); }
  }

  async function deleteFeedback(record: FeedbackRecord) {
    if (!window.confirm("Remove this feedback from active history? The original audio will follow AuraLife's retention policy.")) return;
    try {
      await adminRequest(`/${scope}/voice-feedback/${record.id}`, { method: "DELETE" });
      setNotice("Feedback was removed from your active history."); await load();
    } catch (cause) { setError(cause instanceof Error ? cause.message : "Feedback could not be removed."); }
  }

  const duration = `${Math.floor(seconds / 60).toString().padStart(2, "0")}:${(seconds % 60).toString().padStart(2, "0")}`;
  const filteredRecords = records.filter((record) => {
    const term = search.trim().toLocaleLowerCase();
    return (!term || `${record.case_ref} ${record.therapy_session_id} ${record.healer_name ?? ""} ${record.customer_id}`.toLocaleLowerCase().includes(term))
      && (!languageFilter || record.language === languageFilter)
      && (!statusFilter || record.transcription_status === statusFilter);
  });
  return <main className="voice-feedback-shell">
    <header><span>AURALIFE · {scope === "customer" ? "CUSTOMER PORTAL" : "PRACTITIONER WORKSPACE"}</span><h1>Voice feedback</h1><p>{scope === "customer" ? "Share feedback about a completed session. Original audio is stored securely; transcription is not translated and is only attempted when a provider is configured." : "Review customer-submitted feedback for sessions within your authorized case assignments. Internal practitioner observations remain in their separate workflow."}</p></header>
    {scope === "customer" && <section className="voice-card"><h2>Record feedback</h2><label>Completed session<select value={sessionId} onChange={(event) => setSessionId(event.target.value)} disabled={!!audio || recording === "recording" || recording === "paused"}><option value="">Choose a session</option>{sessions.map((item) => <option key={item.session_id} value={item.session_id}>{item.case_ref} · Session {item.session_number ?? "—"} · {item.booking_reference} · {formatDateTimeInIndia(item.completed_at)}</option>)}</select></label>
      <label>Feedback language<select value={language} onChange={(event) => setLanguage(event.target.value)} disabled={!!audio || recording === "recording" || recording === "paused"}><option value="EN">English</option><option value="TA">தமிழ் (Tamil)</option><option value="HI">हिन्दी (Hindi)</option></select></label>
      <label className="voice-consent"><input type="checkbox" checked={consent} onChange={(event) => setConsent(event.target.checked)} disabled={recording === "recording" || recording === "paused"}/> I consent to AuraLife recording and securely processing this voice feedback for the selected session.</label>
      <div className={`voice-state ${recording}`}><span className="voice-dot"/>{recording === "recording" ? "Recording" : recording === "paused" ? "Paused" : recording === "stopped" ? "Recording ready" : "Microphone off"}<span>Microphone: {microphonePermission}</span><strong>{duration}</strong></div>
      <div className="voice-actions">{recording === "idle" && <button onClick={() => void startRecording()} disabled={!sessionId || !consent}>Start</button>}{recording === "recording" && <><button onClick={pauseRecording}>Pause</button><button onClick={stopRecording}>Stop</button></>}{recording === "paused" && <><button onClick={resumeRecording}>Resume</button><button onClick={stopRecording}>Stop</button></>}{recording === "stopped" && <><button onClick={() => { const player = document.getElementById("recorded-audio") as HTMLAudioElement | null; void player?.play(); }}>Play</button><button className="muted" onClick={resetRecording}>Delete</button><button className="muted" onClick={reRecord} disabled={!consent}>Re-record</button></>}</div>
      {audioUrl && <audio id="recorded-audio" controls src={audioUrl}/>}
      <p className="privacy-notice">Permission is requested after consent and session selection. Audio is accessible only through authenticated, role-checked AuraLife endpoints. A temporary recovery copy is kept in this browser until upload succeeds or you delete it; avoid shared devices. The original recording is never changed by transcript edits.</p>
      {localDraftStatus && <p className="voice-muted" role="status">{localDraftStatus}</p>}
      <button className="submit-feedback" disabled={!audio || seconds < 1 || !sessionId || !consent || busy} onClick={() => void submit()}>{busy ? `Uploading ${uploadProgress}%…` : "Submit feedback"}</button>
      {busy && <progress aria-label="Audio upload progress" max={100} value={uploadProgress} style={{width:"100%"}}/>}
      {error && <p className="voice-error" role="alert">{error}</p>}{notice && <p className="voice-notice" role="status">{notice}</p>}
    </section>}
    <section className="voice-card"><h2>{scope === "customer" ? "My submitted feedback" : "Feedback for authorized sessions"}</h2><div className="history-filters" style={{display:"grid",gridTemplateColumns:"repeat(auto-fit,minmax(170px,1fr))",gap:12,marginBottom:14}}><label>Search<input value={search} onChange={(event) => setSearch(event.target.value)} placeholder="Case, session, healer"/></label><label>Language<select value={languageFilter} onChange={(event) => setLanguageFilter(event.target.value)}><option value="">All languages</option><option value="EN">English</option><option value="TA">Tamil</option><option value="HI">Hindi</option></select></label><label>Transcription<select value={statusFilter} onChange={(event) => setStatusFilter(event.target.value)}><option value="">All statuses</option>{["PENDING","PROCESSING","SUCCEEDED","FAILED"].map((item) => <option key={item}>{item}</option>)}</select></label></div>
      {filteredRecords.map((record) => <article className="feedback-row" key={record.id}><div><strong>{record.case_ref} · Session {record.checkpoint_session ?? "—"}</strong><small>{record.healer_name || "AuraLife healer"} · {formatDateTimeInIndia(record.submitted_at)} · {({EN:"English",TA:"Tamil",HI:"Hindi"} as Record<string,string>)[record.language] || record.language} · {record.recording_duration_seconds ?? "—"} sec</small><small>Customer {record.customer_id} · Booking {record.appointment_id ?? "—"} · Healer {record.healer_id ?? "—"}</small><small>Transcription: {record.transcription_status}{record.transcription_attempts ? ` · ${record.transcription_attempts} attempts` : ""}</small>
        {record.transcript_corrected ? <><small>Original transcription (preserved)</small><p>{record.transcript_original || "Original transcription is not available."}</p><small>Edited transcription</small><p>{record.transcript_corrected}</p></> : record.transcript_original ? <p>{record.transcript_original}</p> : null}
        {record.transcription_error && <small className="voice-error">{record.transcription_error}</small>}
        {editingId === record.id && <div className="edit-transcript" style={{display:"grid",gap:8,marginTop:12}}><label>Editable transcription<textarea rows={4} value={editText} onChange={(event) => setEditText(event.target.value)}/></label><label>Reason for edit<textarea rows={2} maxLength={1000} value={editReason} onChange={(event) => setEditReason(event.target.value)}/></label><div className="voice-actions"><button onClick={() => void saveTranscription(record)} disabled={!editText.trim() || !editReason.trim()}>Save transcription edit</button><button className="muted" onClick={() => setEditingId("")}>Cancel</button></div></div>}
      </div><div className="voice-actions">{record.audio_available ? <><button onClick={() => void playExisting(record.id)}>Play</button><button className="muted" onClick={() => void downloadExisting(record.id)}>Download</button></> : <small>Original audio is no longer available under the retention policy.</small>}{record.transcription_status === "FAILED" && <button className="muted" onClick={() => void retry(record.id)}>Retry transcription</button>}{record.transcription_status === "SUCCEEDED" && <button className="muted" onClick={() => {setEditingId(record.id);setEditText(record.transcript_corrected ?? record.transcript_original ?? "");setEditReason("");}}>Edit transcript</button>}{record.submitted_by_user_id === actorUserId && <button className="muted" onClick={() => void deleteFeedback(record)}>Delete feedback</button>}</div></article>)}
      {!filteredRecords.length && <p className="voice-muted">No feedback matches these filters.</p>}{playingRecord && <audio controls autoPlay src={playingRecord} onEnded={() => { URL.revokeObjectURL(playingRecord); setPlayingRecord(""); }}/>}</section>
    <style jsx>{` :global(body){margin:0;background:#f4f7f5;color:#20382f;font-family:Arial,sans-serif}.voice-feedback-shell{max-width:920px;margin:0 auto;padding:clamp(20px,5vw,56px) 18px}.voice-feedback-shell header{margin-bottom:24px}.voice-feedback-shell header span{font-size:11px;letter-spacing:.14em;color:#537966}.voice-feedback-shell h1{font-size:34px;margin:9px 0}.voice-feedback-shell header p,.voice-muted{color:#718078;line-height:1.6}.voice-card{background:#fff;border:1px solid #e1e9e4;border-radius:16px;padding:24px;margin:16px 0;box-shadow:0 8px 24px #123c2410}.voice-card h2{font-size:18px;margin:0 0 18px}.voice-card>label:not(.voice-consent){display:grid;gap:7px;margin:14px 0;font-size:13px;color:#50675c}.voice-card select{padding:12px;border:1px solid #d9e3dd;border-radius:9px;background:white}.voice-state{display:flex;align-items:center;gap:9px;padding:14px;background:#f5f8f6;border-radius:10px;margin:18px 0;color:#596e63}.voice-state strong{margin-left:auto;font-variant-numeric:tabular-nums}.voice-dot{width:9px;height:9px;border-radius:50%;background:#9aa9a1}.voice-state.recording .voice-dot{background:#c54d42;box-shadow:0 0 0 4px #c54d4220}.voice-actions{display:flex;gap:8px;flex-wrap:wrap}.voice-actions button,.submit-feedback{border:0;border-radius:9px;padding:11px 15px;background:#216d50;color:white;cursor:pointer}.voice-actions .muted{background:#e9f0ec;color:#345b48}.voice-actions button:disabled,.submit-feedback:disabled{opacity:.55;cursor:not-allowed}.voice-card audio{width:100%;margin-top:14px}.privacy-notice{font-size:12px;line-height:1.6;color:#6d7e75;background:#f7faf8;border-left:3px solid #83a994;padding:12px}.voice-consent{display:flex;gap:9px;align-items:flex-start;margin:18px 0;font-size:13px;line-height:1.5}.voice-consent input{margin-top:2px}.submit-feedback{width:100%;font-weight:700;padding:14px}.voice-error,.voice-notice{padding:12px;border-radius:9px;font-size:13px}.voice-error{background:#fff0ee;color:#913d32}.voice-notice{background:#e9f6ef;color:#276448}.feedback-row{display:flex;justify-content:space-between;gap:16px;padding:15px 0;border-top:1px solid #edf1ee}.feedback-row strong,.feedback-row small{display:block}.feedback-row small{margin-top:5px;color:#75847c;font-size:12px}.feedback-row p{line-height:1.6;white-space:pre-wrap}@media(max-width:600px){.feedback-row{flex-direction:column}.voice-card{padding:18px}.voice-feedback-shell h1{font-size:28px}}`}</style>
  </main>;
}
