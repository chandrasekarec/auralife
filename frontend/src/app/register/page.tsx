"use client";

import { useState, type FormEvent } from "react";
import Link from "next/link";
import { Flower2, UserRoundPlus } from "lucide-react";
import { LanguageSwitcher } from "../language-provider";
import ThemeSelector from "../theme-selector";
import { register, type RegistrationResponse } from "../../lib/api";
import type { CountryCode } from "libphonenumber-js/max";
import CountryPhoneField, { normalizeInternationalPhone } from "../country-phone-field";

export default function RegisterPage() {
  const [fullName, setFullName] = useState("");
  const [email, setEmail] = useState("");
  const [phoneRegion, setPhoneRegion] = useState<CountryCode>("IN");
  const [phone, setPhone] = useState("");
  const [phoneValid, setPhoneValid] = useState(true);
  const [password, setPassword] = useState("");
  const [message, setMessage] = useState("");
  const [registration, setRegistration] = useState<RegistrationResponse | null>(null);
  const [submitting, setSubmitting] = useState(false);

  async function createAccount(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setMessage("");
    const phoneE164 = normalizeInternationalPhone(phone, phoneRegion);
    if (!phoneValid || !phoneE164) {
      setMessage("Enter a valid phone number for the selected country.");
      return;
    }
    setSubmitting(true);
    try {
      const result = await register({
        fullName: fullName.trim(),
        email: email.trim(),
        password,
        phoneE164,
      });
      setRegistration(result);
      setPassword("");
    } catch (error) {
      setMessage(error instanceof Error ? error.message : "Registration failed. Please try again.");
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <main className="demo-login">
      <header className="demo-login-header">
        <Link className="brand" href="/">
          <span className="brand-mark"><Flower2 size={22} /></span>
          <span><span className="brand-name">AuraLife</span><span className="brand-sub">Wellness workspace</span></span>
        </Link>
        <div className="topbar-actions">
          <ThemeSelector />
          <LanguageSwitcher />
        </div>
      </header>
      <section className="demo-login-card">
        <span className="demo-login-icon"><UserRoundPlus size={22} /></span>
        <span className="eyebrow">Customer account</span>
        <h1 className="serif">Create an account</h1>
        <p>Register for an AuraLife customer account. Administrator access is provisioned separately.</p>
        {registration ? (
          <p className="demo-login-message" role="status">{registration.message}</p>
        ) : (
          <form onSubmit={createAccount}>
            <label>
              Full name
              <input
                type="text"
                autoComplete="name"
                minLength={2}
                maxLength={160}
                required
                value={fullName}
                onChange={(event) => setFullName(event.target.value)}
              />
            </label>
            <label>
              Email address
              <input
                type="email"
                autoComplete="email"
                maxLength={254}
                required
                value={email}
                onChange={(event) => setEmail(event.target.value)}
              />
            </label>
            <CountryPhoneField
              region={phoneRegion}
              nationalNumber={phone}
              phoneLabel="Phone number"
              countryLabel="Country code"
              optionalPhoneFormat="Stored in international E.164 format."
              namePrefix="register"
              onValidityChange={setPhoneValid}
              onChange={(region, nationalNumber) => {
                setPhoneRegion(region);
                setPhone(nationalNumber);
              }}
            />
            <label>
              Password
              <input
                type="password"
                autoComplete="new-password"
                minLength={12}
                maxLength={128}
                required
                value={password}
                onChange={(event) => setPassword(event.target.value)}
              />
            </label>
            <button className="btn btn-primary" type="submit" disabled={submitting}>
              {submitting ? "Creating account..." : "Create customer account"}
            </button>
          </form>
        )}
        {message && <p className="demo-login-message" role="alert">{message}</p>}
        <Link className="demo-login-back" href="/login">Administrator sign-in</Link>
        <Link className="demo-login-back" href="/">Return to AuraLife</Link>
      </section>
    </main>
  );
}
