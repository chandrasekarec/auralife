"use client";

import Link from "next/link";
import { Flower2 } from "lucide-react";
import { useLanguage } from "./language-provider";
import { publicSiteConfig } from "./public-site-config";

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
              <Link key={serviceSlugs[index]} href={`/programs/${serviceSlugs[index]}`}>{title}</Link>
            ))}
          </nav>

          <section className="global-footer-section">
            <h2>{t.footerClientSupport}</h2>
            <Link href="/book">{t.footerBookSupport}</Link>
            <p>{t.footerSupportCopy}</p>
          </section>

          <section className="global-footer-section">
            <h2>{t.footerLegal}</h2>
            <Link href="/privacy">{t.footerPrivacyNotice}</Link>
            <Link href="/terms">{t.footerTerms}</Link>
            <Link href="/wellness-disclaimer">{t.footerWellnessDisclaimer}</Link>
            <Link href="/cancellation">{t.footerCancellation}</Link>
            <p className="global-footer-small-copy">{t.footerPrivacyCopy}</p>
          </section>

          <section className="global-footer-section">
            <h2>{t.footerContact}</h2>
            <p>{t.footerPhone}: {publicSiteConfig.contact.phone || t.contactNotConfigured}</p>
            <p>{t.footerEmail}: {publicSiteConfig.contact.email || t.contactNotConfigured}</p>
            <p>{t.footerAddress}: {publicSiteConfig.contact.address || t.contactNotConfigured}</p>
            {publicSiteConfig.contact.whatsappUrl
              ? <a href={publicSiteConfig.contact.whatsappUrl}>{t.footerWhatsApp}</a>
              : <p>{t.footerWhatsApp}: {t.contactNotConfigured}</p>}
            <h3>{t.footerSocial}</h3>
            {publicSiteConfig.socialLinks.length
              ? publicSiteConfig.socialLinks.map((item) => <a key={item.label} href={item.url} target="_blank" rel="noreferrer">{item.label}</a>)
              : <p>{t.footerSocialCopy}</p>}
          </section>
        </div>

        <p className="global-footer-disclaimer">{t.disclaimer}</p>
        <div className="global-footer-bottom">
          <span>{t.footerCopyright}</span>
          <Link href="/">{t.footerHome}</Link>
        </div>
      </div>
    </footer>
  );
}
