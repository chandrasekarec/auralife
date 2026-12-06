"use client";

import { useState, type FormEvent } from "react";
import Link from "next/link";
import { Flower2, LockKeyhole, ShieldCheck } from "lucide-react";
import { LanguageSwitcher } from "../language-provider";

export default function LoginPage() {
  const [message, setMessage] = useState("");

  function showDemoNotice(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setMessage("Sign-in is not connected. No credentials were sent or stored.");
  }

  return (
    <main className="demo-login">
      <header className="demo-login-header">
        <Link className="brand" href="/">
          <span className="brand-mark"><Flower2 size={22}/></span>
          <span><span className="brand-name">AuraLife</span><span className="brand-sub">Wellness workspace</span></span>
        </Link>
        <LanguageSwitcher/>
      </header>
      <section className="demo-login-card">
        <span className="demo-login-icon"><LockKeyhole size={22}/></span>
        <span className="eyebrow">Account access</span>
        <h1 className="serif">Welcome back</h1>
        <p>Sign-in preview for the AuraLife frontend.</p>
        <form onSubmit={showDemoNotice}>
          <label>Email address<input type="email" autoComplete="username" required/></label>
          <label>Password<input type="password" autoComplete="current-password" required/></label>
          <button className="btn btn-primary" type="submit">Continue</button>
        </form>
        {message && <p className="demo-login-message" role="status">{message}</p>}
        <div className="demo-login-notice"><ShieldCheck size={17}/><span>Demonstration only: this page does not authenticate users or protect routes. Do not enter real credentials.</span></div>
        <Link className="demo-login-back" href="/">Return to AuraLife</Link>
      </section>
    </main>
  );
}
