"use client";

import { useEffect, useState, type FormEvent } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { Flower2, LockKeyhole, ShieldCheck } from "lucide-react";
import { LanguageSwitcher } from "../language-provider";
import ThemeSelector from "../theme-selector";
import { getAuthenticatedRoles, initializeAuthSession, login } from "../../lib/api";

export default function LoginPage() {
  const router = useRouter();
  const [message, setMessage] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    let active = true;
    void initializeAuthSession().then((authenticated) => {
      if (authenticated && active) {
        const roles = getAuthenticatedRoles();
        router.replace(roles.includes("ADMIN") ? "/admin" : roles.includes("LEAD_PRACTITIONER") ? "/lead" : roles.includes("HEALER") ? "/healer" : roles.includes("CUSTOMER") ? "/portal" : "/book");
      }
    });
    return () => { active = false; };
  }, [router]);

  async function signIn(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setMessage("");
    setSubmitting(true);
    try {
      const account = await login(email.trim(), password);
      setPassword("");
      router.replace(account.roles.includes("ADMIN") ? "/admin" : account.roles.includes("LEAD_PRACTITIONER") ? "/lead" : account.roles.includes("HEALER") ? "/healer" : account.roles.includes("CUSTOMER") ? "/portal" : "/book");
    } catch (error) {
      setMessage(error instanceof Error ? error.message : "Sign-in failed. Please try again.");
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <main className="demo-login">
      <header className="demo-login-header">
        <Link className="brand" href="/">
          <span className="brand-mark"><Flower2 size={22}/></span>
          <span><span className="brand-name">AuraLife</span><span className="brand-sub">Wellness workspace</span></span>
        </Link>
        <div className="topbar-actions">
          <ThemeSelector />
          <LanguageSwitcher/>
        </div>
      </header>
      <section className="demo-login-card">
        <span className="demo-login-icon"><LockKeyhole size={22}/></span>
        <span className="eyebrow">Account access</span>
        <h1 className="serif">Welcome back</h1>
        <p>Sign in with your AuraLife customer or administrator account.</p>
        <form onSubmit={signIn}>
          <label>Email or mobile number<input type="text" autoComplete="username" required value={email} onChange={(event) => setEmail(event.target.value)} /></label>
          <label>Password<input type="password" autoComplete="current-password" required value={password} onChange={(event) => setPassword(event.target.value)} /></label>
          <button className="btn btn-primary" type="submit" disabled={submitting}>{submitting ? "Signing in..." : "Continue"}</button>
        </form>
        {message && <p className="demo-login-message" role="alert">{message}</p>}
        <div className="demo-login-notice"><ShieldCheck size={17}/><span>Credentials are sent to the configured AuraLife API and are not stored in browser storage.</span></div>
        <Link className="demo-login-back" href="/register">Need a customer account? Create one</Link>
        <Link className="demo-login-back" href="/">Return to AuraLife</Link>
      </section>
    </main>
  );
}
