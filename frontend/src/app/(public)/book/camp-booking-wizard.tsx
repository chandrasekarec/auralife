"use client";

import { useEffect, useState, type FormEvent } from "react";
import Link from "next/link";
import { ArrowLeft, CalendarDays, CheckCircle2, Clock3, MapPin } from "lucide-react";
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
  const [countryCode, setCountryCode] = useState("+91");
  const [phone, setPhone] = useState("");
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

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!settings || !campDate || submitting) return;
    if (!event.currentTarget.reportValidity()) return;
    setSubmitting(true);
    setSubmissionError("");
    const request: CampBookingRequest = {
      fullName: fullName.trim(),
      phoneE164: `${countryCode}${phone.replace(/\D/g, "")}`,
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
      <main className="booking-wizard">
        <section className="booking-confirmation" role="status" aria-live="polite">
          <span className="booking-eyebrow">FREE Thursday Healing Camp</span>
          <h1 className="serif">Your camp request was received</h1>
          <p>Your request is pending practitioner approval and is not yet a confirmed appointment.</p>
          <strong className="booking-reference">{reference}</strong>
          <Link className="btn btn-primary" href="/">Return to AuraLife</Link>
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
                  Camp date <span aria-hidden="true">*</span>
                  <select required value={campDate} onChange={(event) => setCampDate(event.target.value)}>
                    {availableDates.map((item) => (
                      <option value={item.date} key={item.date}>
                        {displayCampDate(item.date)} ({item.remainingCapacity} places left)
                      </option>
                    ))}
                  </select>
                </label>
                <label>Full name <span aria-hidden="true">*</span><input required minLength={2} maxLength={160} autoComplete="name" value={fullName} onChange={(event) => setFullName(event.target.value)} /></label>
                <label>Country code <span aria-hidden="true">*</span><input required pattern={"\\+[1-9][0-9]{0,3}"} value={countryCode} onChange={(event) => setCountryCode(event.target.value)} /></label>
                <label>Phone <span aria-hidden="true">*</span><input required pattern="[0-9]{6,14}" inputMode="numeric" autoComplete="tel-national" value={phone} onChange={(event) => setPhone(event.target.value)} /></label>
                <label>Email<input type="email" maxLength={254} autoComplete="email" value={email} onChange={(event) => setEmail(event.target.value)} /></label>
                <label>City<input maxLength={120} autoComplete="address-level2" value={city} onChange={(event) => setCity(event.target.value)} /></label>
                <label>Country<input maxLength={120} autoComplete="country-name" value={country} onChange={(event) => setCountry(event.target.value)} /></label>
              </div>
            </fieldset>

            <fieldset className="booking-step-panel">
              <legend>Consent and notifications</legend>
              <label className="booking-consent">
                <input type="checkbox" required checked={privacyConsent} onChange={(event) => setPrivacyConsent(event.target.checked)} />
                <span><strong>Privacy consent *</strong><small>I agree to the AuraLife privacy policy.</small></span>
              </label>
              <label className="booking-consent">
                <input type="checkbox" required checked={disclaimerConsent} onChange={(event) => setDisclaimerConsent(event.target.checked)} />
                <span><strong>Wellness disclaimer consent *</strong><small>I understand this is a complementary wellness practice.</small></span>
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
