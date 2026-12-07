"use client";

import Link from "next/link";
import { ArrowRight, ShieldCheck } from "lucide-react";
import { useLanguage } from "../../language-provider";

export default function AboutPage() {
  const { t } = useLanguage();

  return (
    <main className="info-page">
      <section className="info-page-hero">
        <div className="container">
          <span className="eyebrow">{t.about}</span>
          <h1 className="serif">{t.aboutPageTitle}</h1>
          <p>{t.aboutPageIntro}</p>
        </div>
      </section>

      <section className="section">
        <div className="container">
          <article className="info-card">
            <ShieldCheck className="info-card-icon" size={25} aria-hidden="true" />
            <h2 className="serif">{t.aboutPhilosophyTitle}</h2>
            <p>{t.aboutPhilosophyCopy}</p>
          </article>
        </div>
      </section>

      <section className="section info-soft-section">
        <div className="container">
          <div className="section-head center">
            <span className="eyebrow">{t.aboutApproachTitle}</span>
            <h2 className="serif">{t.howHealingTitle}</h2>
            <p className="muted">{t.howHealingIntro}</p>
          </div>
          <ol className="info-process-grid">
            {t.howHealingSteps.map(([title, description], index) => (
              <li className="info-card" key={title}>
                <span className="info-step-number">{index + 1}</span>
                <h3 className="serif">{title}</h3>
                <p>{description}</p>
              </li>
            ))}
          </ol>
          <div className="info-page-cta">
            <p>{t.disclaimer}</p>
            <Link className="btn btn-primary" href="/book">{t.bookingCta}<ArrowRight size={16} aria-hidden="true" /></Link>
          </div>
        </div>
      </section>
    </main>
  );
}
