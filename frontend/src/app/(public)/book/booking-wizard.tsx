"use client";

import { useEffect, useRef, useState, useSyncExternalStore, type FormEvent } from "react";
import Link from "next/link";
import { ArrowLeft, ArrowRight, CheckCircle2, Mic, Square } from "lucide-react";
import { useLanguage } from "../../language-provider";
import {
  extractVoiceBooking,
  getPrograms,
  localVoiceAiEnabled,
  submitBooking,
  transcribeVoiceLocally,
  type ApiProgram,
  type BookingRequest,
  type VoiceFollowUpField,
} from "../../../lib/api";
import {
  APP_TIME_ZONE,
  APP_TIME_ZONE_LABEL,
  bookingTimeToIndiaIso,
  todayInIndia,
} from "../../../lib/time";

interface SpeechRecognitionAlternative {
  transcript: string;
}

interface SpeechRecognitionResult extends ArrayLike<SpeechRecognitionAlternative> {
  isFinal: boolean;
}

interface SpeechRecognitionEvent extends Event {
  results: ArrayLike<SpeechRecognitionResult>;
}

interface SpeechRecognitionErrorEvent extends Event {
  error: string;
}

interface SpeechRecognition {
  lang: string;
  continuous: boolean;
  interimResults: boolean;
  onresult: ((event: SpeechRecognitionEvent) => void) | null;
  onerror: ((event: SpeechRecognitionErrorEvent) => void) | null;
  onend: (() => void) | null;
  start(): void;
  stop(): void;
  abort(): void;
}

type SpeechRecognitionConstructor = new () => SpeechRecognition;

declare global {
  interface Window {
    SpeechRecognition?: SpeechRecognitionConstructor;
    webkitSpeechRecognition?: SpeechRecognitionConstructor;
  }
}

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

const times = ["9:00 AM", "10:00 AM", "11:00 AM", "1:00 PM", "2:30 PM", "4:00 PM", "5:00 PM"];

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
  privacyConsent: boolean;
  disclaimerConsent: boolean;
  emailNotificationsConsent: boolean;
  whatsappNotificationsConsent: boolean;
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
  privacyConsent: false,
  disclaimerConsent: false,
  emailNotificationsConsent: false,
  whatsappNotificationsConsent: false,
};

const voiceFollowUpDetailKeys: Record<VoiceFollowUpField, keyof BookingDetails> = {
  fullName: "name",
  countryCode: "countryCode",
  phone: "phone",
  email: "email",
  city: "city",
  country: "country",
  programSlug: "program",
  sessionType: "format",
  date: "date",
  time: "time",
};

const MAX_LOCAL_RECORDING_MS = 90_000;

export default function BookingWizard() {
  const { t, language } = useLanguage();
  const requestedProgram = useSyncExternalStore(subscribeToUrl, getProgramFromUrl, () => "");
  const today = useSyncExternalStore(subscribeToFocus, todayInIndia, () => "");
  const [programs, setPrograms] = useState<ApiProgram[]>([]);
  const [programLoadError, setProgramLoadError] = useState<{ locale: string; message: string } | null>(null);
  const [programsLocale, setProgramsLocale] = useState<string | null>(null);
  const [step, setStep] = useState(1);
  const [details, setDetails] = useState<BookingDetails>(emptyBooking);
  const [reference, setReference] = useState("");
  const [submissionError, setSubmissionError] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [voiceListening, setVoiceListening] = useState(false);
  const [voiceProcessing, setVoiceProcessing] = useState(false);
  const [voiceTranscript, setVoiceTranscript] = useState("");
  const [voiceMessage, setVoiceMessage] = useState("");
  const [voiceFollowUpField, setVoiceFollowUpField] = useState<VoiceFollowUpField | null>(null);
  const [localRecording, setLocalRecording] = useState(false);
  const formRef = useRef<HTMLFormElement>(null);
  const submissionStarted = useRef(false);
  const bookingAttempt = useRef<{ fingerprint: string; key: string } | null>(null);
  const recognitionRef = useRef<SpeechRecognition | null>(null);
  const finalTranscriptRef = useRef("");
  const committedTranscriptRef = useRef("");
  const recognitionFailedRef = useRef(false);
  const stopRecognitionRef = useRef(false);
  const localRecorderRef = useRef<MediaRecorder | null>(null);
  const localStreamRef = useRef<MediaStream | null>(null);
  const localChunksRef = useRef<Blob[]>([]);
  const localStopTimerRef = useRef<number | null>(null);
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
  const voiceFollowUpPrompts: Record<VoiceFollowUpField, string> = {
    fullName: t.bookingVoiceAsk.fullName,
    countryCode: t.bookingVoiceAsk.countryCode,
    phone: t.bookingVoiceAsk.phone,
    email: t.bookingVoiceAsk.email,
    city: t.bookingVoiceAsk.city,
    country: t.bookingVoiceAsk.country,
    programSlug: t.bookingVoiceAsk.programSlug,
    sessionType: t.bookingVoiceAsk.sessionType,
    date: t.bookingVoiceAsk.date,
    time: t.bookingVoiceAsk.time,
  };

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

  useEffect(() => () => {
    if (recognitionRef.current) {
      recognitionRef.current.onend = null;
      recognitionRef.current.abort();
      recognitionRef.current = null;
    }
    if (localStopTimerRef.current !== null) window.clearTimeout(localStopTimerRef.current);
    if (localRecorderRef.current) {
      localRecorderRef.current.onstop = null;
      if (localRecorderRef.current.state === "recording") localRecorderRef.current.stop();
    }
    localStreamRef.current?.getTracks().forEach((track) => track.stop());
  }, []);

  function update<K extends keyof BookingDetails>(key: K, value: BookingDetails[K]) {
    setDetails((current) => ({ ...current, [key]: value }));
    if (voiceFollowUpField && voiceFollowUpDetailKeys[voiceFollowUpField] === key) {
      setVoiceFollowUpField(null);
    }
  }

  function selectProgram(program: string) {
    const nextProgram = availablePrograms.find((item) => item.slug === program);
    setDetails((current) => ({
      ...current,
      program,
      format: nextProgram?.sessionTypes.includes(current.format) ? current.format : "",
    }));
    if (voiceFollowUpField === "programSlug") setVoiceFollowUpField(null);
  }

  function parseSessionType(value: string): BookingDetails["format"] {
    return value === "ONLINE" || value === "DISTANCE" || value === "IN_PERSON" ? value : "";
  }

  async function fillFromVoice(transcript: string) {
    setVoiceProcessing(true);
    setVoiceMessage("");
    try {
      const currentFields = {
        fullName: details.name,
        countryCode: details.countryCode,
        phone: details.phone,
        email: details.email,
        city: details.city,
        country: details.country,
        programSlug: details.program,
        sessionType: details.format,
        date: details.date,
        time: details.time,
      };
      const extraction = await extractVoiceBooking(
        transcript,
        locale,
        currentFields,
        voiceFollowUpField,
      );
      if (extraction.extractedFields.length === 0 && !extraction.followUpField) {
        setVoiceMessage(t.bookingVoiceNoMatches);
        return;
      }

      const matchedProgram = availablePrograms.find((program) => program.slug === extraction.programSlug);
      const requestedFormat = parseSessionType(extraction.sessionType ?? "");
      const requestedTime = extraction.time && times.includes(extraction.time) ? extraction.time : null;
      setVoiceFollowUpField(extraction.followUpField);
      setDetails((current) => {
        const nextProgram = matchedProgram?.slug
          ?? (programsLoading
            ? extraction.programSlug ?? current.program
            : current.program || requestedProgram);
        const nextProgramData = availablePrograms.find((program) => program.slug === nextProgram);
        const nextFormat = requestedFormat
          && (
            programsLoading
              ? Boolean(nextProgram)
              : nextProgram
                ? nextProgramData?.sessionTypes.includes(requestedFormat)
                : true
          )
          ? requestedFormat
          : current.format;
        return {
          ...current,
          name: extraction.fullName ?? current.name,
          countryCode: extraction.countryCode ?? current.countryCode,
          phone: extraction.phone ?? current.phone,
          email: extraction.email ?? current.email,
          city: extraction.city ?? current.city,
          country: extraction.country ?? current.country,
          program: nextProgram,
          format: nextFormat,
          date: extraction.date ?? current.date,
          time: requestedTime ?? current.time,
        };
      });
      setVoiceMessage(extraction.provider === "OLLAMA" ? t.bookingVoiceReview : t.bookingVoiceRulesFallback);
    } catch {
      setVoiceMessage(t.bookingVoiceExtractionError);
    } finally {
      setVoiceProcessing(false);
    }
  }

  async function startLocalWhisperRecording() {
    if (!localVoiceAiEnabled) {
      setVoiceMessage(t.bookingVoiceLocalUnavailable);
      return;
    }
    if (!navigator.mediaDevices?.getUserMedia || typeof MediaRecorder === "undefined") {
      setVoiceMessage(t.voiceUnsupported);
      return;
    }

    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      localStreamRef.current = stream;
      localChunksRef.current = [];
      const mimeType = MediaRecorder.isTypeSupported("audio/webm;codecs=opus")
        ? "audio/webm;codecs=opus"
        : "";
      const recorder = new MediaRecorder(stream, mimeType ? { mimeType } : undefined);
      localRecorderRef.current = recorder;
      recorder.ondataavailable = (event) => {
        if (event.data.size > 0) localChunksRef.current.push(event.data);
      };
      recorder.onerror = () => {
        localStreamRef.current?.getTracks().forEach((track) => track.stop());
        localStreamRef.current = null;
        localRecorderRef.current = null;
        setLocalRecording(false);
        setVoiceListening(false);
        setVoiceMessage(t.bookingVoiceError);
      };
      recorder.onstop = () => {
        if (localStopTimerRef.current !== null) window.clearTimeout(localStopTimerRef.current);
        localStopTimerRef.current = null;
        localStreamRef.current?.getTracks().forEach((track) => track.stop());
        localStreamRef.current = null;
        localRecorderRef.current = null;
        setLocalRecording(false);
        setVoiceListening(false);

        const recording = new Blob(localChunksRef.current, { type: recorder.mimeType || "audio/webm" });
        localChunksRef.current = [];
        if (recording.size === 0) {
          setVoiceMessage(t.bookingVoiceNoMatches);
          return;
        }

        setVoiceProcessing(true);
        void transcribeVoiceLocally(recording)
          .then(async (result) => {
            setVoiceTranscript(result.transcript);
            await fillFromVoice(result.transcript);
          })
          .catch(() => {
            setVoiceProcessing(false);
            setVoiceMessage(t.bookingVoiceLocalUnavailable);
          });
      };
      recorder.start(1000);
      setLocalRecording(true);
      setVoiceListening(true);
      setVoiceMessage(t.bookingVoiceLocalRecording);
      localStopTimerRef.current = window.setTimeout(() => {
        if (recorder.state === "recording") recorder.stop();
      }, MAX_LOCAL_RECORDING_MS);
    } catch {
      localStreamRef.current?.getTracks().forEach((track) => track.stop());
      localStreamRef.current = null;
      localRecorderRef.current = null;
      setLocalRecording(false);
      setVoiceListening(false);
      setVoiceMessage(t.bookingVoiceError);
    }
  }

  function toggleVoiceRecognition() {
    if (voiceListening) {
      if (localRecording) {
        if (localRecorderRef.current?.state === "recording") localRecorderRef.current.stop();
        return;
      }
      stopRecognitionRef.current = true;
      recognitionRef.current?.stop();
      return;
    }

    const Recognition = window.SpeechRecognition ?? window.webkitSpeechRecognition;
    if (!Recognition) {
      if (localVoiceAiEnabled) {
        void startLocalWhisperRecording();
      } else {
        setVoiceMessage(t.voiceUnsupported);
      }
      return;
    }
    const RecognitionConstructor: SpeechRecognitionConstructor = Recognition;

    const recognition = new RecognitionConstructor();
    recognitionFailedRef.current = false;
    stopRecognitionRef.current = false;
    committedTranscriptRef.current = "";
    finalTranscriptRef.current = "";
    setVoiceTranscript("");
    setVoiceMessage("");

    function listen(activeRecognition: SpeechRecognition) {
      activeRecognition.lang = language === "en" ? "en-IN" : "ta-IN";
      activeRecognition.continuous = true;
      activeRecognition.interimResults = true;
      activeRecognition.onresult = (event) => {
        const results = Array.from(event.results);
        finalTranscriptRef.current = results
          .map((result) => result[0]?.transcript ?? "")
          .join(" ")
          .trim();
        setVoiceTranscript(
          [committedTranscriptRef.current, finalTranscriptRef.current].filter(Boolean).join(" "),
        );
      };
      activeRecognition.onerror = (event) => {
        if (event.error !== "no-speech" && event.error !== "aborted") {
          recognitionFailedRef.current = true;
          setVoiceMessage(t.bookingVoiceError);
        }
      };
      activeRecognition.onend = () => {
        const segment = finalTranscriptRef.current;
        if (segment) {
          committedTranscriptRef.current = [committedTranscriptRef.current, segment]
            .filter(Boolean)
            .join(" ");
          setVoiceTranscript(committedTranscriptRef.current);
        }
        finalTranscriptRef.current = "";

        if (recognitionFailedRef.current) {
          recognitionRef.current = null;
          setVoiceListening(false);
          if (committedTranscriptRef.current) {
            void fillFromVoice(committedTranscriptRef.current);
          }
          return;
        }

        if (stopRecognitionRef.current) {
          recognitionRef.current = null;
          setVoiceListening(false);
          stopRecognitionRef.current = false;
          if (committedTranscriptRef.current) {
            void fillFromVoice(committedTranscriptRef.current);
          } else {
            setVoiceMessage(t.bookingVoiceNoMatches);
          }
          return;
        }

        try {
          const nextRecognition = new RecognitionConstructor();
          recognitionRef.current = nextRecognition;
          listen(nextRecognition);
        } catch {
          recognitionRef.current = null;
          setVoiceListening(false);
          setVoiceMessage(t.bookingVoiceError);
        }
      };
      activeRecognition.start();
    }

    try {
      recognitionRef.current = recognition;
      listen(recognition);
      setVoiceListening(true);
    } catch {
      recognitionRef.current = null;
      setVoiceMessage(t.bookingVoiceError);
    }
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
        requestedStartAt: bookingTimeToIndiaIso(details.date, details.time),
        timezone: APP_TIME_ZONE,
        sessionType: details.format,
        privacyConsentAccepted: true,
        wellnessDisclaimerAccepted: true,
        emailNotificationsConsentAccepted: details.emailNotificationsConsent,
        whatsappNotificationsConsentAccepted: details.whatsappNotificationsConsent,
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
            <div className="booking-voice-input">
              <button
                className="booking-secondary-button"
                type="button"
                onClick={toggleVoiceRecognition}
                disabled={voiceProcessing}
                aria-pressed={voiceListening}
              >
                {voiceListening ? <Square size={15} aria-hidden="true" /> : <Mic size={16} aria-hidden="true" />}
                {voiceListening ? t.bookingVoiceStop : t.bookingVoiceStart}
              </button>
              {localVoiceAiEnabled && (
                <button
                  className="booking-secondary-button"
                  type="button"
                  onClick={() => void startLocalWhisperRecording()}
                  disabled={voiceProcessing || voiceListening}
                >
                  <Mic size={15} aria-hidden="true" />
                  {t.bookingVoiceLocalStart}
                </button>
              )}
              <p>{t.bookingVoiceDisclosure}</p>
              {voiceListening && <p role="status">{t.listening}</p>}
              {localRecording && <p role="status">{t.bookingVoiceLocalRecording}</p>}
              {voiceProcessing && <p role="status">{t.bookingVoiceProcessing}</p>}
              {voiceTranscript && <p className="booking-voice-transcript"><strong>{t.bookingVoiceTranscript}:</strong> {voiceTranscript}</p>}
              {voiceMessage && <p role="status" aria-live="polite">{voiceMessage}</p>}
              {voiceFollowUpField && (
                <p role="status" aria-live="polite">{voiceFollowUpPrompts[voiceFollowUpField]}</p>
              )}
            </div>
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
              <div><small>{t.timeZone}</small><strong>{APP_TIME_ZONE} ({APP_TIME_ZONE_LABEL})</strong></div>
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
              <div><small>{t.date} &amp; {t.bookingSelectTime}</small><strong>{details.date} · {details.time} · {APP_TIME_ZONE_LABEL}</strong></div>
            </div>
            <label className="booking-consent"><input type="checkbox" required checked={details.privacyConsent} onChange={(event) => update("privacyConsent", event.target.checked)} /><span><strong>{t.bookingPrivacyConsent} *</strong><small>{t.bookingPrivacyCopy}</small></span></label>
            <label className="booking-consent"><input type="checkbox" required checked={details.disclaimerConsent} onChange={(event) => update("disclaimerConsent", event.target.checked)} /><span><strong>{t.bookingDisclaimerConsent} *</strong><small>{t.disclaimer}</small></span></label>
            <label className="booking-consent"><input type="checkbox" checked={details.emailNotificationsConsent} disabled={!details.email} onChange={(event) => update("emailNotificationsConsent", event.target.checked)} /><span><strong>{t.emailNotificationsTitle}</strong><small>{t.emailNotificationsCopy}</small></span></label>
            <label className="booking-consent"><input type="checkbox" checked={details.whatsappNotificationsConsent} onChange={(event) => update("whatsappNotificationsConsent", event.target.checked)} /><span><strong>{t.whatsappNotificationsTitle}</strong><small>{t.whatsappNotificationsCopy}</small></span></label>
          </fieldset>

          {submissionError && <p className="booking-error" role="alert">{submissionError}</p>}
          <div className="booking-wizard-actions">
            {step > 1 && <button className="booking-secondary-button" type="button" onClick={() => setStep((current) => Math.max(current - 1, 1))}><ArrowLeft size={16} aria-hidden="true" />{t.bookingPrevious}</button>}
            {step < 4
              ? <button className="btn btn-primary" type="button" disabled={voiceListening || voiceProcessing || (step === 2 && (programsLoading || !selectedProgram))} onClick={validateAndContinue}>{t.bookingNext}<ArrowRight size={16} aria-hidden="true" /></button>
              : <button className="btn btn-primary" type="submit" disabled={submitting}>{submitting ? t.bookingSubmitting : t.bookingConfirm}<CheckCircle2 size={17} aria-hidden="true" /></button>}
          </div>
        </form>
      </div>
    </main>
  );
}
