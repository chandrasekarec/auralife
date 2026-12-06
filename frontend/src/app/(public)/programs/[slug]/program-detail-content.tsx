"use client";

import Link from "next/link";
import { ArrowLeft, ArrowRight, ShieldCheck } from "lucide-react";
import { useLanguage } from "../../../language-provider";

const programSlugs = [
  "diabetes",
  "cardiac-bypass-support",
  "knee-joint-pain",
  "parental-couple",
  "financial-healing",
  "adhd-addiction",
];

const schedules = [
  ["7", "4 weeks"],
  ["7", "5 weeks"],
  ["7", "4 weeks"],
  ["7", "4 weeks"],
  ["7", "5 weeks"],
  ["7", "4 weeks"],
];

export default function ProgramDetailContent({ slug }: { slug: string }) {
  const { t } = useLanguage();
  const index = programSlugs.indexOf(slug);

  if (index < 0) {
    return <main className="program-page"><div className="container"><h1>Program not found</h1><Link href="/#packages">Browse programs</Link></div></main>;
  }

  const title = t.packageTitles[index];
  const description = t.packageCopy[index];
  const [sessions, duration] = schedules[index];

  return (
    <main className="program-page">
      <header className="program-hero">
        <div className="container">
          <Link className="program-back-link" href="/#packages"><ArrowLeft size={15}/>{t.programs}</Link>
          <div className="eyebrow">{t.healingPrograms}</div>
          <h1 className="serif">{title}</h1>
          <p>{description}</p>
          <Link className="btn btn-primary" href={`/book?package=${slug}`}>{t.bookHealing}<ArrowRight size={15}/></Link>
        </div>
      </header>
      <div className="container program-content">
        <section className="program-disclaimer"><ShieldCheck size={19}/><p>{t.disclaimer}</p></section>
        <div className="program-columns">
          <section className="program-panel">
            <h2>{t.programObjectivesTitle}</h2>
            <ul>{t.programObjectives.map((objective) => <li key={objective}>{objective}</li>)}</ul>
          </section>
          <section className="program-panel">
            <h2>{t.programWhoTitle}</h2>
            <p>{t.programWhoCopy}</p>
          </section>
        </div>
        <section className="program-panel">
          <h2>{t.programProcessTitle}</h2>
          <div className="program-process-list">{t.programProcessSteps.map(([stage, copy]) => <article key={stage}><strong>{stage}</strong><p>{copy}</p></article>)}</div>
        </section>
        <div className="program-columns">
          <section className="program-panel">
            <h2>{t.programSessionsTitle}</h2>
            <p>{sessions} illustrative sessions</p>
            <h3>{t.programDurationTitle}</h3>
            <p>{duration}</p>
            <small>{t.programScheduleCopy}</small>
          </section>
          <section className="program-panel">
            <h2>{t.programPricingTitle}</h2>
            <p>{t.programPricingUnavailable}</p>
          </section>
        </div>
        <section className="program-panel">
          <h2>{t.programFaqsTitle}</h2>
          <div className="home-faq-list">{t.programFAQs.map(([question, answer]) => <details key={question}><summary>{question}</summary><p>{answer}</p></details>)}</div>
        </section>
        <div className="program-bottom-cta"><p>{t.bookingNotPersisted}</p><Link className="btn btn-primary" href={`/book?package=${slug}`}>{t.bookHealing}<ArrowRight size={15}/></Link></div>
      </div>
    </main>
  );
}
