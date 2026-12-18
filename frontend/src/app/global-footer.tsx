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
  const { practitioner, contact, socialLinks } = publicSiteConfig;
  const hasContactDetails = Boolean(contact.phone || contact.email || contact.address || contact.whatsappUrl);
  const hasSocialLinks = socialLinks.length > 0;

  return (
    <footer className="global-footer">
      <div className="global-footer-container">
        <div className={`global-footer-grid ${hasContactDetails || hasSocialLinks ? "" : "without-contact"}`}>
          <section className="global-footer-brand">
            <Link className="global-footer-logo" href="/" aria-label={t.homeLinkLabel}>
              <span className="global-footer-mark"><Flower2 size={22} aria-hidden="true"/></span>
              <span className="global-footer-brand-name">AuraLife</span>
            </Link>
            <p>{t.trilingualFooter}</p>
          </section>

          <nav className="global-footer-section" aria-label={t.footerQuickLinks}>
            <h2>{t.footerQuickLinks}</h2>
            <Link href="/">{t.footerHome}</Link>
            <Link href="/about">{t.about}</Link>
            <Link href="/conditions">{t.conditions}</Link>
            <Link href="/healing-support">{t.navHealingSupport}</Link>
            <Link href="/chakras">{t.chakras}</Link>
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
          </section>

          <section className="global-footer-section">
            <h2>{t.footerLegal}</h2>
            <Link href="/privacy">{t.footerPrivacyNotice}</Link>
            <Link href="/terms">{t.footerTerms}</Link>
            <Link href="/wellness-disclaimer">{t.footerWellnessDisclaimer}</Link>
            <Link href="/cancellation">{t.footerCancellation}</Link>
          </section>

          {(hasContactDetails || hasSocialLinks) && (
            <section className="global-footer-section">
              <h2>{t.footerContact}</h2>
              <p className="global-footer-practitioner"><strong>{practitioner.name}</strong><br />{t.footerPractitionerTitle}</p>
              {contact.phone && <p>{t.footerPhone}: <a href={`tel:${contact.phone.replace(/\s/g, "")}`}>{contact.phone}</a></p>}
              {contact.email && <p>{t.footerEmail}: <a href={`mailto:${contact.email}`}>{contact.email}</a></p>}
              {contact.address && <p>{t.footerAddress}: {contact.address}</p>}
              {contact.whatsappUrl && contact.phone && (
                <p>
                  {t.footerWhatsApp}:{" "}
                  <a href={contact.whatsappUrl} target="_blank" rel="noreferrer">{contact.phone}</a>
                </p>
              )}
              {hasSocialLinks && <>
                <h3>{t.footerSocial}</h3>
                {socialLinks.map((item) => <a key={item.label} href={item.url} target="_blank" rel="noreferrer">{item.label}</a>)}
              </>}
            </section>
          )}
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
