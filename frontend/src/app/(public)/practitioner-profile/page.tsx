"use client";

import Link from "next/link";
import { ArrowLeft, ArrowRight } from "lucide-react";
import { useLanguage } from "../../language-provider";
import { publicSiteConfig } from "../../public-site-config";

export default function PractitionerProfilePage() {
  const { t, language } = useLanguage();
  const { practitioner } = publicSiteConfig;
  const storyLanguage = language === "tx" ? "ta-Latn" : language;

  return (
    <main className="info-page practitioner-profile-page">
      <section className="info-page-hero">
        <div className="container">
          <span className="eyebrow">{t.practitionerProfileLabel}</span>
          <h1 className="serif">{practitioner.name}</h1>
          <p className="practitioner-profile-role">{practitioner.role}</p>
          <p className="practitioner-tagline">{t.practitionerTagline}</p>
        </div>
      </section>

      <section className="section">
        <div className="container about-copy-narrow">
          <article className="info-card practitioner-card">
            <div className="practitioner-story" lang={storyLanguage}>
              <section aria-labelledby="practitioner-journey-title">
                <h2 className="serif" id="practitioner-journey-title">{t.practitionerJourneyTitle}</h2>
                {t.practitionerBio.map((paragraph) => <p key={paragraph}>{paragraph}</p>)}
                <p className="practitioner-reflection"><em>{t.practitionerReflectionQuestion}</em></p>
                {t.practitionerBioAfterQuestion.map((paragraph) => <p key={paragraph}>{paragraph}</p>)}
              </section>
              <section aria-labelledby="practitioner-alignment-title">
                <h2 className="serif" id="practitioner-alignment-title">{t.practitionerAlignmentTitle}</h2>
                {t.practitionerAlignmentCopy.map((paragraph) => <p key={paragraph}>{paragraph}</p>)}
              </section>
              <section aria-labelledby="practitioner-commitment-title">
                <h2 className="serif" id="practitioner-commitment-title">{t.practitionerCommitmentTitle}</h2>
                <p>{t.practitionerCommitmentCopy}</p>
              </section>
            </div>
            <aside className="about-disclaimer" aria-labelledby="profile-disclaimer-title">
              <h2 id="profile-disclaimer-title">{t.aboutMedicalDisclaimerTitle}</h2>
              <p>{t.aboutMedicalDisclaimer}</p>
            </aside>
            <div className="about-profile-actions">
              <Link className="btn btn-outline" href="/about#connect-with-auralife">
                <ArrowLeft size={16} aria-hidden="true" />{t.aboutConnectTitle}
              </Link>
              <Link className="btn btn-primary" href="/book">
                {t.aboutBookSession}<ArrowRight size={16} aria-hidden="true" />
              </Link>
            </div>
          </article>
        </div>
      </section>
    </main>
  );
}
