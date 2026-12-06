"use client";

import { useRef, useState, useSyncExternalStore, type FormEvent } from "react";
import Link from "next/link";
import { ArrowLeft, ArrowRight, CheckCircle2, Mic, ShieldCheck, UserRound } from "lucide-react";
import { LanguageSwitcher, useLanguage } from "../../language-provider";

const programs = [
  { slug: "diabetes", sessions: 7, duration: "4 weeks" },
  { slug: "cardiac-bypass-support", sessions: 7, duration: "5 weeks" },
  { slug: "knee-joint-pain", sessions: 7, duration: "4 weeks" },
  { slug: "parental-couple", sessions: 7, duration: "4 weeks" },
  { slug: "financial-healing", sessions: 7, duration: "5 weeks" },
  { slug: "adhd-addiction", sessions: 7, duration: "4 weeks" },
  { slug: "free-sample", sessions: 1, duration: "1 session" },
];

function subscribeToUrl(onChange: () => void) {
  window.addEventListener("popstate", onChange);
  return () => window.removeEventListener("popstate", onChange);
}

function getProgramFromUrl() {
  return new URLSearchParams(window.location.search).get("package") || "";
}

function subscribeToFocus(onChange: () => void) {
  window.addEventListener("focus", onChange);
  return () => window.removeEventListener("focus", onChange);
}

function getToday() {
  return new Date().toISOString().slice(0, 10);
}

const times = ["9:00 AM", "10:00 AM", "11:00 AM", "1:00 PM", "2:30 PM", "4:00 PM", "5:00 PM"];
const zones = ["Asia/Kolkata (IST)", "America/New_York (EST)", "Europe/London (GMT)", "Asia/Dubai (GST)"];

type BookingDetails = {
  program: string;
  name: string;
  phone: string;
  email: string;
  age: string;
  location: string;
  conditions: number[];
  notes: string;
  medications: string;
  date: string;
  time: string;
  timezone: string;
  privacyConsent: boolean;
  disclaimerConsent: boolean;
};

const emptyBooking: BookingDetails = {
  program: "free-sample",
  name: "",
  phone: "",
  email: "",
  age: "",
  location: "",
  conditions: [],
  notes: "",
  medications: "",
  date: "",
  time: "",
  timezone: zones[0],
  privacyConsent: false,
  disclaimerConsent: false,
};

export default function BookingWizard() {
  const { language, t } = useLanguage();
  const requestedProgram = useSyncExternalStore(subscribeToUrl, getProgramFromUrl, () => "");
  const today = useSyncExternalStore(subscribeToFocus, getToday, () => "");
  const [step, setStep] = useState(1);
  const [details, setDetails] = useState<BookingDetails>(emptyBooking);
  const [reference, setReference] = useState("");
  const [listening, setListening] = useState(false);
  const formRef = useRef<HTMLFormElement>(null);
  const submissionStarted = useRef(false);
  const selectedProgramSlug = programs.some((program) => program.slug === requestedProgram) ? requestedProgram : details.program;
  const programIndex = programs.findIndex((program) => program.slug === selectedProgramSlug);
  const selectedProgramName = selectedProgramSlug === "free-sample" || programIndex < 0
    ? t.samplePackage
    : t.packageTitles[programIndex];

  function update<K extends keyof BookingDetails>(key: K, value: BookingDetails[K]) {
    setDetails((current) => ({ ...current, [key]: value }));
  }

  function validateAndContinue() {
    if (!formRef.current?.reportValidity()) return;
    if (step === 1 && selectedProgramSlug !== details.program) update("program", selectedProgramSlug);
    setStep((current) => Math.min(current + 1, 5));
  }

  function submitRequest(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (step < 5) {
      validateAndContinue();
      return;
    }
    if (submissionStarted.current || !formRef.current?.reportValidity()) return;

    submissionStarted.current = true;
    setReference(`AL-DEMO-${Math.floor(100000 + Math.random() * 900000)}`);
    setDetails(emptyBooking);
    setStep(6);
  }

  function toggleCondition(index: number) {
    setDetails((current) => ({
      ...current,
      conditions: current.conditions.includes(index)
        ? current.conditions.filter((item) => item !== index)
        : [...current.conditions, index],
    }));
  }

  function startVoiceEntry() {
    type RecognitionLike = {
      lang: string;
      onstart: () => void;
      onend: () => void;
      onresult: (event: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void;
      start: () => void;
    };
    const speechWindow = window as Window & {
      SpeechRecognition?: new () => RecognitionLike;
      webkitSpeechRecognition?: new () => RecognitionLike;
    };
    const Recognition = speechWindow.SpeechRecognition || speechWindow.webkitSpeechRecognition;
    if (!Recognition) {
      window.alert(t.voiceUnsupported);
      return;
    }
    const recognition = new Recognition();
    recognition.lang = language === "ta" || language === "tx" ? "ta-IN" : "en-IN";
    recognition.onstart = () => setListening(true);
    recognition.onend = () => setListening(false);
    recognition.onresult = (event) => update("notes", event.results[0][0].transcript);
    recognition.start();
  }

  if (step === 6) {
    return (
      <main className="booking-wizard">
        <section className="booking-confirmation" role="status" aria-live="polite">
          <CheckCircle2 size={54} aria-hidden="true"/>
          <span className="booking-eyebrow">{t.bookingReference}</span>
          <h1 className="serif">{t.bookingConfirmationTitle}</h1>
          <p>{t.bookingConfirmationCopy}</p>
          <strong className="booking-reference">{reference}</strong>
          <p className="booking-demo-warning"><ShieldCheck size={17}/>{t.bookingNotPersisted}</p>
          <Link className="btn btn-primary" href="/">{t.returnHome}</Link>
        </section>
      </main>
    );
  }

  return (
    <main className="booking-wizard">
      <header className="booking-wizard-header">
        <Link className="brand" href="/">
          <span className="brand-mark"><UserRound size={20}/></span>
          <span><span className="brand-name">AuraLife</span><span className="brand-sub">{t.setupPortal}</span></span>
        </Link>
        <div className="booking-header-actions">
          <LanguageSwitcher/>
          <Link className="back-link" href="/"><ArrowLeft size={16}/>{t.backToWebsite}</Link>
        </div>
      </header>

      <div className="booking-wizard-content">
        <div className="booking-wizard-intro">
          <span className="eyebrow">{t.wellnessProfile}</span>
          <h1 className="serif">{t.bookingTitle}</h1>
          <p>{t.bookingCopy}</p>
        </div>

        <ol className="booking-progress" aria-label="Booking steps">
          {t.bookingStepLabels.map((label, index) => {
            const number = index + 1;
            return (
              <li className={number === step ? "current" : number < step ? "complete" : ""} key={label}>
                <span aria-current={number === step ? "step" : undefined}>{number < step ? "✓" : number}</span>
                <small>{label}</small>
              </li>
            );
          })}
        </ol>

        <form className="booking-wizard-form" ref={formRef} onSubmit={submitRequest} noValidate>
          <fieldset className="booking-step-panel" disabled={step !== 1} hidden={step !== 1}>
            <legend>{t.bookingStepLabels[0]}</legend>
            <p className="booking-step-copy">{t.bookingProgramPrompt}</p>
            <div className="booking-program-grid">
              {programs.map((program, index) => {
                const title = program.slug === "free-sample" ? t.samplePackage : t.packageTitles[index];
                const active = selectedProgramSlug === program.slug;
                return (
                  <label className={`booking-program-option ${active ? "selected" : ""}`} key={program.slug}>
                    <input type="radio" name="program" required checked={active} onChange={() => update("program", program.slug)}/>
                    <span><strong>{title}</strong><small>{program.sessions} {t.bookingSessions} · {program.duration}</small></span>
                  </label>
                );
              })}
            </div>
            <p className="booking-step-copy">{t.bookingInfoPrompt}</p>
          </fieldset>

          <fieldset className="booking-step-panel" disabled={step !== 2} hidden={step !== 2}>
            <legend>{t.bookingStepLabels[1]}</legend>
            <p className="booking-step-copy">{t.bookingInfoPrompt}</p>
            <div className="booking-fields-grid">
              <label>{t.fullName} <span aria-hidden="true">*</span><input name="name" autoComplete="name" required minLength={2} value={details.name} onChange={(event) => update("name", event.target.value)}/></label>
              <label>{t.phone} <span aria-hidden="true">*</span><input name="phone" type="tel" inputMode="tel" autoComplete="tel" required pattern={"\\+?[1-9][0-9]{6,14}"} title={t.bookingPhoneFormat} value={details.phone} onChange={(event) => update("phone", event.target.value)}/><small>{t.bookingPhoneFormat}</small></label>
              <label>{t.bookingEmail} <small>{t.bookingOptional}</small><input name="email" type="email" autoComplete="email" value={details.email} onChange={(event) => update("email", event.target.value)}/></label>
              <label>{t.age} <small>{t.bookingOptional}</small><input name="age" type="number" min="1" max="120" value={details.age} onChange={(event) => update("age", event.target.value)}/></label>
              <label className="wide-field">{t.location} <small>{t.bookingOptional}</small><input name="location" autoComplete="address-level2" value={details.location} onChange={(event) => update("location", event.target.value)}/></label>
            </div>
          </fieldset>

          <fieldset className="booking-step-panel" disabled={step !== 3} hidden={step !== 3}>
            <legend>{t.bookingStepLabels[2]}</legend>
            <p className="booking-step-copy">{t.bookingWellnessPrompt}</p>
            <span className="booking-field-label">{t.feeling} <small>{t.bookingOptional}</small></span>
            <div className="condition-picks">
              {t.conditionOptions.map((condition, index) => (
                <button type="button" className={details.conditions.includes(index) ? "selected" : ""} key={condition} aria-pressed={details.conditions.includes(index)} onClick={() => toggleCondition(index)}>
                  {details.conditions.includes(index) ? "✓ " : ""}{condition}
                </button>
              ))}
            </div>
            <div className="voice-row">
              <button type="button" className={listening ? "mic listening" : "mic"} onClick={startVoiceEntry}><Mic size={17}/>{listening ? t.listening : t.voiceDetails}</button>
              <span>{t.typeBelow}</span>
            </div>
            <label>{t.notesPlaceholder} <small>{t.bookingOptional}</small><textarea rows={4} value={details.notes} onChange={(event) => update("notes", event.target.value)}/></label>
            <label>{t.medications} <small>{t.bookingOptional}</small><textarea rows={3} value={details.medications} onChange={(event) => update("medications", event.target.value)}/></label>
            <label className="booking-upload">{t.uploadRecords} <small>{t.bookingOptional} · {t.fileTypes}</small><input type="file" accept=".pdf,.jpg,.jpeg,.png" multiple/><small>Files are not uploaded or saved in this demonstration.</small></label>
          </fieldset>

          <fieldset className="booking-step-panel" disabled={step !== 4} hidden={step !== 4}>
            <legend>{t.bookingStepLabels[3]}</legend>
            <p className="booking-step-copy">{t.bookingTimePrompt}</p>
            <div className="booking-fields-grid">
              <label>{t.date} <span aria-hidden="true">*</span><input type="date" name="date" min={today} required value={details.date} onChange={(event) => update("date", event.target.value)}/><small>{t.bookingDatePast}</small></label>
              <label>{t.bookingSelectTime} <span aria-hidden="true">*</span><select name="time" required value={details.time} onChange={(event) => update("time", event.target.value)}><option value="">{t.bookingSelectTime}</option>{times.map((time) => <option key={time}>{time}</option>)}</select></label>
              <label className="wide-field">{t.timeZone}<select name="timezone" value={details.timezone} onChange={(event) => update("timezone", event.target.value)}>{zones.map((zone) => <option key={zone}>{zone}</option>)}</select></label>
            </div>
          </fieldset>

          <fieldset className="booking-step-panel" disabled={step !== 5} hidden={step !== 5}>
            <legend>{t.bookingReviewTitle}</legend>
            <div className="booking-review-grid">
              <div><small>{t.selectedProgram}</small><strong>{selectedProgramName}</strong></div>
              <div><small>{t.fullName}</small><strong>{details.name}</strong></div>
              <div><small>{t.phone}</small><strong>{details.phone}</strong></div>
              <div><small>{t.bookingEmail}</small><strong>{details.email || "—"}</strong></div>
              <div><small>{t.date} &amp; {t.bookingSelectTime}</small><strong>{details.date} · {details.time} · {details.timezone}</strong></div>
              <div><small>{t.feeling}</small><strong>{details.conditions.length ? details.conditions.map((index) => t.conditionOptions[index]).join(", ") : t.bookingOptional}</strong></div>
            </div>
            <p className="booking-demo-warning"><ShieldCheck size={17}/>{t.bookingPrivacyCopy}</p>
            <label className="booking-consent"><input type="checkbox" required checked={details.privacyConsent} onChange={(event) => update("privacyConsent", event.target.checked)}/><span><strong>{t.bookingPrivacyConsent} *</strong><small>{t.bookingPrivacyCopy}</small></span></label>
            <label className="booking-consent"><input type="checkbox" required checked={details.disclaimerConsent} onChange={(event) => update("disclaimerConsent", event.target.checked)}/><span><strong>{t.bookingDisclaimerConsent} *</strong><small>{t.disclaimer}</small></span></label>
            <p className="booking-step-copy">{t.bookingDemoNotice}</p>
          </fieldset>

          <div className="booking-wizard-actions">
            {step > 1 && <button className="booking-secondary-button" type="button" onClick={() => setStep((current) => Math.max(current - 1, 1))}><ArrowLeft size={16}/>{t.bookingPrevious}</button>}
            {step < 5
              ? <button className="btn btn-primary" type="button" onClick={validateAndContinue}>{t.bookingNext}<ArrowRight size={16}/></button>
              : <button className="btn btn-primary" type="submit">{t.bookingConfirm}<CheckCircle2 size={17}/></button>}
          </div>
        </form>
      </div>
    </main>
  );
}
