"use client";

import { useEffect, useState, type FormEvent } from "react";
import Link from "next/link";
import { ArrowLeft, CalendarDays, CheckCircle2, Clock3, Copy, MapPin } from "lucide-react";
import type { CountryCode } from "libphonenumber-js/max";
import CountryPhoneField, { normalizeInternationalPhone } from "../../country-phone-field";
import {
  getHealingCampSettings,
  submitCampBooking,
  type CampBookingRequest,
  type HealingCampSettings,
} from "../../../lib/api";

type CampBookingWizardProps = {
  initialDate: string;
};


function displayCampDate(value: string) {
  return new Intl.DateTimeFormat("en-IN", {
    weekday: "long",
    day: "numeric",
    month: "long",
    year: "numeric",
    timeZone: "UTC",
  }).format(new Date(`${value}T00:00:00Z`));
}

export default function CampBookingWizard({ initialDate }: CampBookingWizardProps) {
  const [settings, setSettings] = useState<HealingCampSettings | null>(null);
  const [loadError, setLoadError] = useState("");
  const [campDate, setCampDate] = useState(initialDate);
  const [fullName, setFullName] = useState("");
  const [phoneRegion, setPhoneRegion] = useState<CountryCode>("IN");
  const [phone, setPhone] = useState("");
  const [phoneValid, setPhoneValid] = useState(true);
  const [email, setEmail] = useState("");
  const [city, setCity] = useState("");
  const [country, setCountry] = useState("");
  const [privacyConsent, setPrivacyConsent] = useState(false);
  const [disclaimerConsent, setDisclaimerConsent] = useState(false);
  const [emailNotifications, setEmailNotifications] = useState(false);
  const [whatsappNotifications, setWhatsappNotifications] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [submissionError, setSubmissionError] = useState("");
  const [reference, setReference] = useState("");
  const [referenceCopied, setReferenceCopied] = useState(false);
  const [copyError, setCopyError] = useState("");

  useEffect(() => {
    let active = true;
    getHealingCampSettings()
      .then((result) => {
        if (!active) return;
        setSettings(result);
        const dates = result.upcomingDates.filter((item) => item.remainingCapacity > 0);
        if (!dates.some((item) => item.date === initialDate)) {
          setCampDate(dates[0]?.date ?? "");
        }
      })
      .catch((error: unknown) => {
        if (active) setLoadError(error instanceof Error ? error.message : "Camp settings could not be loaded.");
      });
    return () => { active = false; };
  }, [initialDate]);

  async function copyBookingReference() {
    setCopyError("");
    try {
      if (navigator.clipboard?.writeText) {
        try {
          await navigator.clipboard.writeText(reference);
        } catch {
          const textArea = document.createElement("textarea");
          textArea.value = reference;
          textArea.style.position = "fixed";
          textArea.style.opacity = "0";
          document.body.appendChild(textArea);
          textArea.select();
          const copied = document.execCommand("copy");
          textArea.remove();
          if (!copied) throw new Error("Copy is unavailable");
        }
      } else {
        const textArea = document.createElement("textarea");
        textArea.value = reference;
        textArea.style.position = "fixed";
        textArea.style.opacity = "0";
        document.body.appendChild(textArea);
        textArea.select();
        const copied = document.execCommand("copy");
        textArea.remove();
        if (!copied) throw new Error("Copy is unavailable");
      }
      setReferenceCopied(true);
      window.setTimeout(() => setReferenceCopied(false), 1800);
    } catch {
      setReferenceCopied(false);
      setCopyError("Could not copy the reference. Please select and copy it manually.");
    }
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!settings || !campDate || submitting) return;
    if (!event.currentTarget.reportValidity()) return;
    const phoneE164 = normalizeInternationalPhone(phone, phoneRegion);
    if (!phoneValid || !phoneE164) {
      setSubmissionError("Enter a valid phone number for the selected country.");
      return;
    }
    setSubmitting(true);
    setSubmissionError("");
    const request: CampBookingRequest = {
      fullName: fullName.trim(),
      phoneE164,
      ...(email.trim() ? { email: email.trim() } : {}),
      ...(city.trim() ? { city: city.trim() } : {}),
      ...(country.trim() ? { country: country.trim() } : {}),
      campDate,
      privacyConsentAccepted: true,
      wellnessDisclaimerAccepted: true,
      emailNotificationsConsentAccepted: emailNotifications,
      whatsappNotificationsConsentAccepted: whatsappNotifications,
    };
    try {
      const result = await submitCampBooking(request, crypto.randomUUID());
      setReference(result.bookingReference);
    } catch (error) {
      setSubmissionError(error instanceof Error ? error.message : "The camp booking could not be submitted.");
    } finally {
      setSubmitting(false);
    }
  }

  if (reference) {
    return (
      <main className="booking-wizard booking-confirmation-page">
        <section className="booking-confirmation" role="status" aria-live="polite">
          <CheckCircle2 size={54} aria-hidden="true" />
          <h1 className="serif">Booking successful</h1>
          <p>Your Thursday Healing Camp request was received. It is pending practitioner approval and is not yet a confirmed appointment.</p>
          <div className="booking-reference-block">
            <span className="booking-reference-label">Booking reference</span>
            <div className="booking-reference-row">
              <strong className="booking-reference">{reference}</strong>
              <button
                className="booking-copy-button"
                type="button"
                onClick={copyBookingReference}
                aria-label={`Copy booking reference ${reference}`}
              >
                <Copy size={15} aria-hidden="true" />
                {referenceCopied ? "Copied" : "Copy"}
              </button>
            </div>
            {copyError && <p className="booking-copy-error" role="alert">{copyError}</p>}
          </div>
          <p className="booking-status-line">Request status: <strong className="booking-status-badge">PENDING</strong></p>
          <Link className="btn btn-primary" href="/">Return to Home</Link>
        </section>
      </main>
    );
  }

  const availableDates = settings?.upcomingDates.filter((item) => item.remainingCapacity > 0) ?? [];
  const unavailable = settings && (!settings.enabled || !settings.bookingAvailable || availableDates.length === 0);

  return (
    <main className="booking-wizard">
      <div className="booking-wizard-header">
        <Link className="back-link" href="/"><ArrowLeft size={16} aria-hidden="true" /> Back to AuraLife</Link>
      </div>
      <div className="booking-wizard-content">
        <div className="booking-wizard-intro">
          <span className="booking-eyebrow">FREE Thursday Healing Camp</span>
          <h1 className="serif">Request a free healing session</h1>
          <p>
            Join our free healing camp every Thursday. Your request will follow the existing
            practitioner approval workflow.
          </p>
        </div>

        {!settings && !loadError && <p className="booking-step-copy" role="status">Loading camp details…</p>}
        {loadError && <p className="booking-error" role="alert">{loadError}</p>}
        {unavailable && <p className="booking-error" role="alert">Thursday Free Healing Camp booking is currently unavailable.</p>}

        {settings && settings.enabled && !unavailable && (
          <form className="booking-wizard-form camp-booking-form" onSubmit={submit} noValidate>
            <div className="camp-booking-details">
              <span><CalendarDays size={18} aria-hidden="true" /> Every Thursday</span>
              <span><Clock3 size={18} aria-hidden="true" /> {settings.timings}</span>
              <a href={settings.mapsDestinationUrl} target="_blank" rel="noreferrer">
                <MapPin size={18} aria-hidden="true" /> {settings.address}
              </a>
            </div>

            <fieldset className="booking-step-panel">
              <legend>Camp date and your details</legend>
              <div className="booking-fields-grid">
                <label>
                  <span className="booking-field-label">Camp date<span className="booking-required-mark" aria-hidden="true">*</span></span>
                  <select required value={campDate} onChange={(event) => setCampDate(event.target.value)}>
                    {availableDates.map((item) => (
                      <option value={item.date} key={item.date}>
                        {displayCampDate(item.date)} ({item.remainingCapacity} places left)
                      </option>
                    ))}
                  </select>
                </label>
                <label><span className="booking-field-label">Full name<span className="booking-required-mark" aria-hidden="true">*</span></span><input required placeholder="Full name" minLength={2} maxLength={160} autoComplete="name" value={fullName} onChange={(event) => setFullName(event.target.value)} /></label>
                <div className="camp-phone-field">
                  <CountryPhoneField
                    region={phoneRegion}
                    nationalNumber={phone}
                    phoneLabel="Phone"
                    countryLabel="Country code"
                    optionalPhoneFormat="Enter a valid national or international phone number."
                    namePrefix="camp"
                    onValidityChange={setPhoneValid}
                    onChange={(region, nationalNumber) => {
                      setPhoneRegion(region);
                      setPhone(nationalNumber);
                    }}
                  />
                </div>
                <label>Email<input type="email" placeholder="name@example.com" maxLength={254} autoComplete="email" value={email} onChange={(event) => setEmail(event.target.value)} /></label>
                <label>City<input maxLength={120} placeholder="City" autoComplete="address-level2" value={city} onChange={(event) => setCity(event.target.value)} /></label>
                <label>Country<input maxLength={120} placeholder="Country" autoComplete="country-name" value={country} onChange={(event) => setCountry(event.target.value)} /></label>
              </div>
            </fieldset>

            <fieldset className="booking-step-panel">
              <legend>Consent and notifications</legend>
              <label className="booking-consent">
                <input type="checkbox" required checked={privacyConsent} onChange={(event) => setPrivacyConsent(event.target.checked)} />
                <span><strong><span>Privacy consent</span><span className="booking-required-mark" aria-hidden="true">*</span></strong><small>I agree to the AuraLife privacy policy.</small></span>
              </label>
              <label className="booking-consent">
                <input type="checkbox" required checked={disclaimerConsent} onChange={(event) => setDisclaimerConsent(event.target.checked)} />
                <span><strong><span>Wellness disclaimer consent</span><span className="booking-required-mark" aria-hidden="true">*</span></strong><small>I understand this is a complementary wellness practice.</small></span>
              </label>
              <label className="booking-consent">
                <input type="checkbox" checked={emailNotifications} disabled={!email} onChange={(event) => setEmailNotifications(event.target.checked)} />
                <span><strong>Email notifications</strong><small>Receive booking updates by email.</small></span>
              </label>
              <label className="booking-consent">
                <input type="checkbox" checked={whatsappNotifications} onChange={(event) => setWhatsappNotifications(event.target.checked)} />
                <span><strong>WhatsApp notifications</strong><small>Receive booking updates by WhatsApp.</small></span>
              </label>
            </fieldset>

            {submissionError && <p className="booking-error" role="alert">{submissionError}</p>}
            <button className="btn btn-primary" type="submit" disabled={submitting}>
              {submitting ? "Submitting…" : "Request FREE Thursday Healing Camp"}
              <CheckCircle2 size={17} aria-hidden="true" />
            </button>
          </form>
        )}
      </div>
    </main>
  );
}
