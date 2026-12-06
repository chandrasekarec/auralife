"use client";

import { useRef, useState, useSyncExternalStore, type FormEvent } from "react";
import Link from "next/link";
import { ArrowLeft, ArrowRight, CheckCircle2, ShieldCheck } from "lucide-react";
import { useLanguage } from "../../language-provider";

const programs = [
  { slug: "diabetes" },
  { slug: "cardiac-bypass-support" },
  { slug: "knee-joint-pain" },
  { slug: "parental-couple" },
  { slug: "financial-healing" },
  { slug: "adhd-addiction" },
  { slug: "free-sample" },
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
  const now = new Date();
  return new Date(now.getTime() - now.getTimezoneOffset() * 60000).toISOString().slice(0, 10);
}

const times = ["9:00 AM", "10:00 AM", "11:00 AM", "1:00 PM", "2:30 PM", "4:00 PM", "5:00 PM"];
const zones = ["Asia/Kolkata (IST)", "America/New_York (EST)", "Europe/London (GMT)", "Asia/Dubai (GST)"];

type BookingDetails = {
  program: string;
  name: string;
  countryCode: string;
  phone: string;
  email: string;
  city: string;
  country: string;
  format: string;
  date: string;
  time: string;
  timezone: string;
  privacyConsent: boolean;
  disclaimerConsent: boolean;
};

const emptyBooking: BookingDetails = {
  program: "",
  name: "",
  countryCode: "",
  phone: "",
  email: "",
  city: "",
  country: "",
  format: "",
  date: "",
  time: "",
  timezone: zones[0],
  privacyConsent: false,
  disclaimerConsent: false,
};

export default function BookingWizard() {
  const { t } = useLanguage();
  const requestedProgram = useSyncExternalStore(subscribeToUrl, getProgramFromUrl, () => "");
  const today = useSyncExternalStore(subscribeToFocus, getToday, () => "");
  const [step, setStep] = useState(1);
  const [details, setDetails] = useState<BookingDetails>(emptyBooking);
  const [reference, setReference] = useState("");
  const formRef = useRef<HTMLFormElement>(null);
  const submissionStarted = useRef(false);
  const selectedProgram = programs.some((program) => program.slug === details.program)
    ? details.program
    : programs.some((program) => program.slug === requestedProgram) ? requestedProgram : "";
  const programIndex = programs.findIndex((program) => program.slug === selectedProgram);
  const selectedProgramName = selectedProgram === "free-sample" || programIndex < 0
    ? t.samplePackage
    : t.packageTitles[programIndex];

  function update<K extends keyof BookingDetails>(key: K, value: BookingDetails[K]) {
    setDetails((current) => ({ ...current, [key]: value }));
  }

  function validateAndContinue() {
    if (!formRef.current?.reportValidity()) return;
    setStep((current) => Math.min(current + 1, 4));
  }

  function submitRequest(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (step < 4) {
      validateAndContinue();
      return;
    }
    if (submissionStarted.current || !formRef.current?.reportValidity()) return;

    submissionStarted.current = true;
    setReference(`AL-DEMO-${Math.floor(100000 + Math.random() * 900000)}`);
    setDetails(emptyBooking);
    setStep(5);
  }

  if (step === 5) {
    return (
      <main className="booking-wizard">
        <section className="booking-confirmation" role="status" aria-live="polite">
          <CheckCircle2 size={54} aria-hidden="true" />
          <span className="booking-eyebrow">{t.bookingReference}</span>
          <h1 className="serif">{t.bookingConfirmationTitle}</h1>
          <p>{t.bookingConfirmationCopy}</p>
          <strong className="booking-reference">{reference}</strong>
          <p className="booking-demo-warning"><ShieldCheck size={17} aria-hidden="true" />{t.bookingNotPersisted}</p>
          <Link className="btn btn-primary" href="/">{t.returnHome}</Link>
        </section>
      </main>
    );
  }

  return (
    <main className="booking-wizard">
      <div className="booking-wizard-content">
        <div className="booking-wizard-intro">
          <span className="eyebrow">{t.wellnessProfile}</span>
          <h1 className="serif">{t.bookingTitle}</h1>
          <p>{t.bookingCopy}</p>
        </div>

        <ol className="booking-progress" aria-label={t.bookingStepsAria}>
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
            <p className="booking-step-copy">{t.bookingPersonalPrompt}</p>
            <div className="booking-fields-grid">
              <label className="wide-field">{t.fullName} <span aria-hidden="true">*</span><input name="name" autoComplete="name" required minLength={2} value={details.name} onChange={(event) => update("name", event.target.value)} /></label>
              <label>{t.bookingCountryCode} <span aria-hidden="true">*</span><input name="countryCode" type="text" inputMode="tel" autoComplete="tel-country-code" placeholder="+1" required pattern={"\\+[1-9][0-9]{0,3}"} title={t.bookingCountryCode} value={details.countryCode} onChange={(event) => update("countryCode", event.target.value)} /></label>
              <label>{t.phone} <span aria-hidden="true">*</span><input name="phone" type="tel" inputMode="numeric" autoComplete="tel-national" required pattern="[0-9]{6,14}" title={t.bookingPhoneFormat} value={details.phone} onChange={(event) => update("phone", event.target.value)} /><small>{t.bookingPhoneFormat}</small></label>
              <label>{t.bookingEmail} <small>{t.bookingOptional}</small><input name="email" type="email" autoComplete="email" value={details.email} onChange={(event) => update("email", event.target.value)} /></label>
              <label>{t.bookingCity} <small>{t.bookingOptional}</small><input name="city" autoComplete="address-level2" value={details.city} onChange={(event) => update("city", event.target.value)} /></label>
              <label>{t.bookingCountry} <small>{t.bookingOptional}</small><input name="country" autoComplete="country-name" value={details.country} onChange={(event) => update("country", event.target.value)} /></label>
            </div>
          </fieldset>

          <fieldset className="booking-step-panel" disabled={step !== 2} hidden={step !== 2}>
            <legend>{t.bookingStepLabels[1]}</legend>
            <p className="booking-step-copy">{t.bookingProgramPrompt}</p>
            <div className="booking-program-grid">
              {programs.map((program, index) => {
                const title = program.slug === "free-sample" ? t.samplePackage : t.packageTitles[index];
                return (
                  <label className={`booking-program-option ${selectedProgram === program.slug ? "selected" : ""}`} key={program.slug}>
                    <input type="radio" name="program" required checked={selectedProgram === program.slug} onChange={() => update("program", program.slug)} />
                    <span><strong>{title}</strong></span>
                  </label>
                );
              })}
            </div>
          </fieldset>

          <fieldset className="booking-step-panel" disabled={step !== 3} hidden={step !== 3}>
            <legend>{t.bookingStepLabels[2]}</legend>
            <p className="booking-step-copy">{t.bookingTimePrompt}</p>
            <div className="booking-fields-grid">
              <label>{t.bookingPreferredFormat} <span aria-hidden="true">*</span><select name="format" required value={details.format} onChange={(event) => update("format", event.target.value)}><option value="">{t.bookingSelectFormat}</option>{t.bookingFormats.map((format) => <option key={format}>{format}</option>)}</select><small>{t.bookingFormatAvailabilityNote}</small></label>
              <label>{t.date} <span aria-hidden="true">*</span><input type="date" name="date" min={today} required value={details.date} onChange={(event) => update("date", event.target.value)} /><small>{t.bookingDatePast}</small></label>
              <label>{t.bookingSelectTime} <span aria-hidden="true">*</span><select name="time" required value={details.time} onChange={(event) => update("time", event.target.value)}><option value="">{t.bookingSelectTime}</option>{times.map((time) => <option key={time}>{time}</option>)}</select></label>
              <label>{t.timeZone}<small>{t.bookingOptional}</small><select name="timezone" value={details.timezone} onChange={(event) => update("timezone", event.target.value)}>{zones.map((zone) => <option key={zone}>{zone}</option>)}</select></label>
            </div>
          </fieldset>

          <fieldset className="booking-step-panel" disabled={step !== 4} hidden={step !== 4}>
            <legend>{t.bookingReviewTitle}</legend>
            <div className="booking-review-grid">
              <div><small>{t.selectedProgram}</small><strong>{selectedProgramName}</strong></div>
              <div><small>{t.fullName}</small><strong>{details.name}</strong></div>
              <div><small>{t.phone}</small><strong>{details.countryCode} {details.phone}</strong></div>
              <div><small>{t.bookingEmail}</small><strong>{details.email || "—"}</strong></div>
              <div><small>{t.bookingCity} / {t.bookingCountry}</small><strong>{[details.city, details.country].filter(Boolean).join(", ") || "—"}</strong></div>
              <div><small>{t.bookingPreferredFormat}</small><strong>{details.format}</strong></div>
              <div><small>{t.date} &amp; {t.bookingSelectTime}</small><strong>{details.date} · {details.time} · {details.timezone}</strong></div>
            </div>
            <p className="booking-demo-warning"><ShieldCheck size={17} aria-hidden="true" />{t.bookingPrivacyCopy}</p>
            <label className="booking-consent"><input type="checkbox" required checked={details.privacyConsent} onChange={(event) => update("privacyConsent", event.target.checked)} /><span><strong>{t.bookingPrivacyConsent} *</strong><small>{t.bookingPrivacyCopy}</small></span></label>
            <label className="booking-consent"><input type="checkbox" required checked={details.disclaimerConsent} onChange={(event) => update("disclaimerConsent", event.target.checked)} /><span><strong>{t.bookingDisclaimerConsent} *</strong><small>{t.disclaimer}</small></span></label>
            <p className="booking-step-copy">{t.bookingDemoNotice}</p>
          </fieldset>

          <div className="booking-wizard-actions">
            {step > 1 && <button className="booking-secondary-button" type="button" onClick={() => setStep((current) => Math.max(current - 1, 1))}><ArrowLeft size={16} aria-hidden="true" />{t.bookingPrevious}</button>}
            {step < 4
              ? <button className="btn btn-primary" type="button" onClick={validateAndContinue}>{t.bookingNext}<ArrowRight size={16} aria-hidden="true" /></button>
              : <button className="btn btn-primary" type="submit">{t.bookingConfirm}<CheckCircle2 size={17} aria-hidden="true" /></button>}
          </div>
        </form>
      </div>
    </main>
  );
}
