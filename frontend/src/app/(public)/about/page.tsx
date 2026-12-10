"use client";

import Link from "next/link";
import { ArrowRight } from "lucide-react";
import { useLanguage } from "../../language-provider";
import { publicSiteConfig } from "../../public-site-config";
import EnergyFlow from "../../energy-flow";

export default function AboutPage() {
  const { t } = useLanguage();
  const { practitioner, contact } = publicSiteConfig;

  return (
    <main className="info-page about-us-page">
      <section className="info-page-hero energy-flow-host" id="about-aura-life">
        <EnergyFlow variant="quiet" />
        <div className="container">
          <span className="eyebrow">{t.about}</span>
          <h1 className="serif">{t.aboutPageTitle}</h1>
          <p>{t.aboutPageIntro}</p>
          <p className="about-intro-copy">{t.aboutIntroCopy}</p>
        </div>
      </section>

      <section className="section" id="vision">
        <div className="container about-copy-narrow">
          <div className="section-head">
            <h2 className="serif">{t.aboutVisionTitle}</h2>
            <p className="muted">{t.aboutVisionCopy}</p>
          </div>
        </div>
      </section>

      <section className="section info-soft-section" id="mission">
        <div className="container about-copy-narrow">
          <div className="section-head">
            <h2 className="serif">{t.aboutMissionTitle}</h2>
            <p className="muted">{t.aboutMissionCopy}</p>
          </div>
        </div>
      </section>

      <section className="section energy-flow-host" id="philosophy">
        <EnergyFlow variant="quiet" />
        <div className="container">
          <div className="section-head center">
            <h2 className="serif">{t.aboutPhilosophyTitle}</h2>
            <p className="muted">{t.aboutPhilosophyCopy}</p>
          </div>
          <ul className="info-process-grid about-values-grid">
            {t.aboutValues.map(([title, copy]) => (
              <li className="info-card" key={title}>
                <h3 className="serif">{title}</h3>
                <p>{copy}</p>
              </li>
            ))}
          </ul>
        </div>
      </section>

      <section className="section info-soft-section" id="approach">
        <div className="container about-copy-narrow">
          <div className="section-head">
            <h2 className="serif">{t.aboutApproachTitle}</h2>
            <p className="muted">{t.aboutApproachCopy}</p>
          </div>
          <aside className="about-disclaimer" aria-labelledby="medical-disclaimer-title">
            <h3 id="medical-disclaimer-title">{t.aboutMedicalDisclaimerTitle}</h3>
            <p>{t.aboutMedicalDisclaimer}</p>
          </aside>
        </div>
      </section>

      <section className="section" id="meet-our-practitioner">
        <div className="container about-copy-narrow">
          <article className="info-card about-practitioner-card">
            <h2 className="serif">{t.aboutMeetTitle}</h2>
            <h3 className="serif">{practitioner.name}</h3>
            <p className="practitioner-role">{practitioner.role}</p>
            <p>{t.aboutPractitionerIntro}</p>
            <Link className="btn btn-outline" href="/practitioner-profile">
              {t.aboutPractitionerLink}<ArrowRight size={16} aria-hidden="true" />
            </Link>
          </article>
        </div>
      </section>

      <section className="section info-soft-section" id="why-choose-auralife">
        <div className="container">
          <div className="section-head center">
            <h2 className="serif">{t.aboutWhyChooseTitle}</h2>
          </div>
          <ul className="info-process-grid about-values-grid">
            {t.aboutReasons.map(([title, copy]) => (
              <li className="info-card" key={title}>
                <h3 className="serif">{title}</h3>
                <p>{copy}</p>
              </li>
            ))}
          </ul>
        </div>
      </section>

      <section className="section" id="our-commitment">
        <div className="container about-copy-narrow">
          <article className="info-card">
            <h2 className="serif">{t.aboutCommitmentTitle}</h2>
            <p>{t.aboutCommitmentCopy}</p>
          </article>
        </div>
      </section>

      <section className="section info-soft-section" id="connect-with-auralife">
        <div className="container about-copy-narrow">
          <article className="info-card about-connect-card">
            <h2 className="serif">{t.aboutConnectTitle}</h2>
            <p>{t.aboutConnectCopy}</p>
            <address className="about-contact-list">
              {contact.phone && <p>{t.footerPhone}: <a href={`tel:${contact.phone.replace(/\s/g, "")}`}>{contact.phone}</a></p>}
              {contact.email && <p>{t.footerEmail}: <a href={`mailto:${contact.email}`}>{contact.email}</a></p>}
              {contact.address && <p>{t.footerAddress}: {contact.address}</p>}
              {contact.whatsappUrl && <p><a href={contact.whatsappUrl} target="_blank" rel="noreferrer">{t.footerWhatsApp}</a></p>}
            </address>
            <Link className="btn btn-primary" href="/book">
              {t.aboutBookSession}<ArrowRight size={16} aria-hidden="true" />
            </Link>
          </article>
        </div>
      </section>
    </main>
  );
}
