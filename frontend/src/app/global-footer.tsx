"use client";

import Link from "next/link";
import { Flower2 } from "lucide-react";
import { useLanguage } from "./language-provider";

const serviceSlugs = [
  "diabetes",
  "cardiac-bypass-support",
  "knee-joint-pain",
  "parental-couple",
  "financial-healing",
  "adhd-addiction",
];

export default function GlobalFooter() {
  const { t } = useLanguage();

  return (
    <footer className="global-footer">
      <div className="global-footer-container">
        <div className="global-footer-grid">
          <section className="global-footer-brand">
            <Link className="global-footer-logo" href="/" aria-label="AuraLife home">
              <span className="global-footer-mark"><Flower2 size={22} aria-hidden="true"/></span>
              <span className="global-footer-brand-name">AuraLife</span>
            </Link>
            <p>{t.trilingualFooter}</p>
          </section>

          <nav className="global-footer-section" aria-label={t.footerQuickLinks}>
            <h2>{t.footerQuickLinks}</h2>
            <Link href="/">{t.footerHome}</Link>
            <Link href="/#about">{t.about}</Link>
            <Link href="/#conditions">{t.conditions}</Link>
            <Link href="/#chakra">{t.chakras}</Link>
            <Link href="/book">{t.bookHealing}</Link>
          </nav>

          <nav className="global-footer-section" aria-label={t.footerOurServices}>
            <h2>{t.footerOurServices}</h2>
            {t.packageTitles.map((title, index) => (
              <Link key={serviceSlugs[index]} href={`/book?package=${serviceSlugs[index]}`}>{title}</Link>
            ))}
          </nav>

          <section className="global-footer-section">
            <h2>{t.footerClientSupport}</h2>
            <Link href="/book">{t.footerBookSupport}</Link>
            <p>{t.footerSupportCopy}</p>
          </section>

          <section className="global-footer-section">
            <h2>{t.footerLegal}</h2>
            <a href="#global-footer-privacy">{t.footerPrivacyNotice}</a>
            <a href="#global-footer-disclaimer">{t.footerWellnessDisclaimer}</a>
            <p id="global-footer-privacy" className="global-footer-small-copy">{t.footerPrivacyCopy}</p>
          </section>

          <section className="global-footer-section">
            <h2>{t.footerContact}</h2>
            <p>{t.footerContactCopy}</p>
            <h3>{t.footerSocial}</h3>
            <p>{t.footerSocialCopy}</p>
          </section>
        </div>

        <p id="global-footer-disclaimer" className="global-footer-disclaimer">{t.disclaimer}</p>
        <div className="global-footer-bottom">
          <span>{t.footerCopyright}</span>
          <Link href="/">{t.footerHome}</Link>
        </div>
      </div>
    </footer>
  );
}
