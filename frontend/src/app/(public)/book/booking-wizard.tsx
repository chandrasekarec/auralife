"use client";

import { useEffect, useRef, useState, useSyncExternalStore, type FormEvent } from "react";
import Link from "next/link";
import { ArrowLeft, ArrowRight, CheckCircle2 } from "lucide-react";
import { useLanguage } from "../../language-provider";
import { getPrograms, submitBooking, type ApiProgram, type BookingRequest } from "../../../lib/api";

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
const zones = [
  { value: "Asia/Kolkata", label: "Asia/Kolkata (IST)" },
  { value: "America/New_York", label: "America/New_York (EST)" },
  { value: "Europe/London", label: "Europe/London (GMT)" },
  { value: "Asia/Dubai", label: "Asia/Dubai (GST)" },
];

type BookingDetails = {
  program: string;
  name: string;
  countryCode: string;
  phone: string;
  email: string;
  city: string;
  country: string;
  format: BookingRequest["sessionType"] | "";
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
  timezone: zones[0].value,
  privacyConsent: false,
  disclaimerConsent: false,
};

function dateTimeInZone(date: string, time: string, timezone: string) {
  const match = /^(\d{1,2}):(\d{2}) (AM|PM)$/.exec(time);
  if (!match) throw new Error("Choose a valid appointment time.");
  const hour12 = Number(match[1]);
  const minute = Number(match[2]);
  const hour = (hour12 % 12) + (match[3] === "PM" ? 12 : 0);
  const [year, month, day] = date.split("-").map(Number);
  const expectedLocal = Date.UTC(year, month - 1, day, hour, minute);
  const formatter = new Intl.DateTimeFormat("en-CA", {
    timeZone: timezone,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
    hourCycle: "h23",
  });
  const utcGuess = expectedLocal;
  const parts = formatter.formatToParts(new Date(utcGuess));
  const values = Object.fromEntries(parts.map((part) => [part.type, part.value]));
  const localAtGuess = Date.UTC(
    Number(values.year),
    Number(values.month) - 1,
    Number(values.day),
    Number(values.hour),
    Number(values.minute),
  );
  const instant = new Date(expectedLocal - (localAtGuess - utcGuess));
  const resolved = formatter.formatToParts(instant);
  const resolvedValues = Object.fromEntries(resolved.map((part) => [part.type, part.value]));
  if (
    Number(resolvedValues.year) !== year ||
    Number(resolvedValues.month) !== month ||
    Number(resolvedValues.day) !== day ||
    Number(resolvedValues.hour) !== hour ||
    Number(resolvedValues.minute) !== minute
  ) {
    throw new Error("That local time is not valid in the selected timezone. Choose another time.");
  }
  return instant.toISOString();
}

export default function BookingWizard() {
  const { t, language } = useLanguage();
  const requestedProgram = useSyncExternalStore(subscribeToUrl, getProgramFromUrl, () => "");
  const today = useSyncExternalStore(subscribeToFocus, getToday, () => "");
  const [programs, setPrograms] = useState<ApiProgram[]>([]);
  const [programLoadError, setProgramLoadError] = useState<{ locale: string; message: string } | null>(null);
  const [programsLocale, setProgramsLocale] = useState<string | null>(null);
  const [step, setStep] = useState(1);
  const [details, setDetails] = useState<BookingDetails>(emptyBooking);
  const [reference, setReference] = useState("");
  const [submissionError, setSubmissionError] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const formRef = useRef<HTMLFormElement>(null);
  const submissionStarted = useRef(false);
  const bookingAttempt = useRef<{ fingerprint: string; key: string } | null>(null);
  const locale = language === "tx" ? "tanglish" : language;
  const programsLoading = programsLocale !== locale;
  const availablePrograms = programsLoading ? [] : programs;
  const currentProgramLoadError = programLoadError?.locale === locale ? programLoadError.message : "";
  const selectedProgram = availablePrograms.some((program) => program.slug === details.program)
    ? details.program
    : availablePrograms.some((program) => program.slug === requestedProgram) ? requestedProgram : "";
  const selectedProgramData = availablePrograms.find((program) => program.slug === selectedProgram);
  const selectedProgramName = selectedProgramData?.title ?? "";
  const availableSessionTypes = (selectedProgramData?.sessionTypes ?? [])
    .filter((type): type is BookingRequest["sessionType"] =>
      type === "ONLINE" || type === "DISTANCE" || type === "IN_PERSON");
  const sessionFormatOptions = [
    { value: "ONLINE", label: t.bookingFormats[0] },
    { value: "DISTANCE", label: t.bookingFormats[1] },
    { value: "IN_PERSON", label: t.bookingFormats[2] },
  ] as const;

  useEffect(() => {
    let active = true;
    getPrograms(locale)
      .then((result) => {
        if (active) {
          setPrograms(result);
          setProgramLoadError(null);
        }
      })
      .catch(() => {
        if (active) setProgramLoadError({ locale, message: t.contentUnavailable });
      })
      .finally(() => {
        if (active) setProgramsLocale(locale);
      });
    return () => { active = false; };
  }, [locale, t.contentUnavailable]);

  function update<K extends keyof BookingDetails>(key: K, value: BookingDetails[K]) {
    setDetails((current) => ({ ...current, [key]: value }));
  }

  function selectProgram(program: string) {
    const nextProgram = availablePrograms.find((item) => item.slug === program);
    setDetails((current) => ({
      ...current,
      program,
      format: nextProgram?.sessionTypes.includes(current.format) ? current.format : "",
    }));
  }

  function parseSessionType(value: string): BookingDetails["format"] {
    return value === "ONLINE" || value === "DISTANCE" || value === "IN_PERSON" ? value : "";
  }

  function validateAndContinue() {
    if (!formRef.current?.reportValidity()) return;
    setStep((current) => Math.min(current + 1, 4));
  }

  async function submitRequest(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (step < 4) {
      validateAndContinue();
      return;
    }
    if (submissionStarted.current || submitting || !formRef.current?.reportValidity()) return;
    if (!selectedProgram || !details.format) {
      setSubmissionError(t.bookingNoPrograms);
      return;
    }
    const digits = details.phone.replace(/\D/g, "");
    setSubmissionError("");
    setSubmitting(true);
    try {
      const bookingRequest: BookingRequest = {
        fullName: details.name.trim(),
        phoneE164: `${details.countryCode}${digits}`,
        ...(details.email.trim() ? { email: details.email.trim() } : {}),
        ...(details.city.trim() ? { city: details.city.trim() } : {}),
        ...(details.country.trim() ? { country: details.country.trim() } : {}),
        programSlug: selectedProgram,
        requestedStartAt: dateTimeInZone(details.date, details.time, details.timezone),
        timezone: details.timezone,
        sessionType: details.format,
        privacyConsentAccepted: true,
        wellnessDisclaimerAccepted: true,
      };
      const fingerprint = JSON.stringify(bookingRequest);
      const idempotencyKey = bookingAttempt.current?.fingerprint === fingerprint
        ? bookingAttempt.current.key
        : crypto.randomUUID();
      bookingAttempt.current = { fingerprint, key: idempotencyKey };
      const result = await submitBooking(bookingRequest, idempotencyKey);
      submissionStarted.current = true;
      bookingAttempt.current = null;
      setReference(result.bookingReference);
      setDetails(emptyBooking);
      setStep(5);
    } catch (error) {
      setSubmissionError(error instanceof Error ? error.message : t.bookingSubmissionError);
    } finally {
      setSubmitting(false);
    }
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
              {availablePrograms.map((program) => {
                return (
                  <label className={`booking-program-option ${selectedProgram === program.slug ? "selected" : ""}`} key={program.slug}>
                    <input type="radio" name="program" required checked={selectedProgram === program.slug} onChange={() => selectProgram(program.slug)} />
                    <span><strong>{program.title}</strong></span>
                  </label>
                );
              })}
              {currentProgramLoadError && <p className="booking-error" role="alert">{currentProgramLoadError}</p>}
              {programsLoading && <p className="booking-step-copy" role="status">{t.contentLoading}</p>}
              {!programsLoading && !currentProgramLoadError && availablePrograms.length === 0 && <p className="booking-step-copy">{t.bookingNoPrograms}</p>}
            </div>
          </fieldset>

          <fieldset className="booking-step-panel" disabled={step !== 3} hidden={step !== 3}>
            <legend>{t.bookingStepLabels[2]}</legend>
            <p className="booking-step-copy">{t.bookingTimePrompt}</p>
            <div className="booking-fields-grid">
              <label>{t.bookingPreferredFormat} <span aria-hidden="true">*</span><select name="format" required value={details.format} onChange={(event) => update("format", parseSessionType(event.target.value))}><option value="">{t.bookingSelectFormat}</option>{sessionFormatOptions.filter((option) => availableSessionTypes.includes(option.value)).map((option) => <option key={option.value} value={option.value}>{option.label}</option>)}</select><small>{t.bookingFormatAvailabilityNote}</small></label>
              <label>{t.date} <span aria-hidden="true">*</span><input type="date" name="date" min={today} required value={details.date} onChange={(event) => update("date", event.target.value)} /><small>{t.bookingDatePast}</small></label>
              <label>{t.bookingSelectTime} <span aria-hidden="true">*</span><select name="time" required value={details.time} onChange={(event) => update("time", event.target.value)}><option value="">{t.bookingSelectTime}</option>{times.map((time) => <option key={time}>{time}</option>)}</select></label>
              <label>{t.timeZone}<small>{t.bookingOptional}</small><select name="timezone" value={details.timezone} onChange={(event) => update("timezone", event.target.value)}>{zones.map((zone) => <option key={zone.value} value={zone.value}>{zone.label}</option>)}</select></label>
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
              <div><small>{t.bookingPreferredFormat}</small><strong>{details.format === "ONLINE" ? t.bookingFormats[0] : details.format === "DISTANCE" ? t.bookingFormats[1] : t.bookingFormats[2]}</strong></div>
              <div><small>{t.date} &amp; {t.bookingSelectTime}</small><strong>{details.date} · {details.time} · {details.timezone}</strong></div>
            </div>
            <label className="booking-consent"><input type="checkbox" required checked={details.privacyConsent} onChange={(event) => update("privacyConsent", event.target.checked)} /><span><strong>{t.bookingPrivacyConsent} *</strong><small>{t.bookingPrivacyCopy}</small></span></label>
            <label className="booking-consent"><input type="checkbox" required checked={details.disclaimerConsent} onChange={(event) => update("disclaimerConsent", event.target.checked)} /><span><strong>{t.bookingDisclaimerConsent} *</strong><small>{t.disclaimer}</small></span></label>
          </fieldset>

          {submissionError && <p className="booking-error" role="alert">{submissionError}</p>}
          <div className="booking-wizard-actions">
            {step > 1 && <button className="booking-secondary-button" type="button" onClick={() => setStep((current) => Math.max(current - 1, 1))}><ArrowLeft size={16} aria-hidden="true" />{t.bookingPrevious}</button>}
            {step < 4
              ? <button className="btn btn-primary" type="button" disabled={step === 2 && (programsLoading || !selectedProgram)} onClick={validateAndContinue}>{t.bookingNext}<ArrowRight size={16} aria-hidden="true" /></button>
              : <button className="btn btn-primary" type="submit" disabled={submitting}>{submitting ? t.bookingSubmitting : t.bookingConfirm}<CheckCircle2 size={17} aria-hidden="true" /></button>}
          </div>
        </form>
      </div>
    </main>
  );
}
