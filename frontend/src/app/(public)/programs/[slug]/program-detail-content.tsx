"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { ArrowLeft, ArrowRight, ShieldCheck } from "lucide-react";
import { useLanguage } from "../../../language-provider";
import { ApiError, getProgram, type ApiProgram } from "../../../../lib/api";
import EnergyFlow from "../../../energy-flow";

export default function ProgramDetailContent({ slug }: { slug: string }) {
  const { t, language } = useLanguage();
  const locale = language === "tx" ? "tanglish" : language;
  const requestKey = `${slug}:${locale}`;
  const [lookup, setLookup] = useState<{
    key: string;
    program: ApiProgram | null;
    notFound: boolean;
    failed: boolean;
  } | null>(null);
  const currentLookup = lookup?.key === requestKey ? lookup : null;

  useEffect(() => {
    let active = true;
    getProgram(slug, locale)
      .then((result) => {
        if (active) setLookup({ key: requestKey, program: result, notFound: false, failed: false });
      })
      .catch((error: unknown) => {
        if (!active) return;
        setLookup({
          key: requestKey,
          program: null,
          notFound: error instanceof ApiError && error.status === 404,
          failed: !(error instanceof ApiError && error.status === 404),
        });
      });
    return () => { active = false; };
  }, [requestKey, slug, locale]);

  if (!currentLookup) {
    return <main className="program-page"><div className="container"><p role="status">{t.contentLoading}</p></div></main>;
  }
  if (currentLookup.notFound) {
    return <main className="program-page"><div className="container"><h1>Wellness program not found</h1><Link href="/#packages">Browse wellness programs</Link></div></main>;
  }
  const program = currentLookup.program;
  if (currentLookup.failed || !program) {
    return <main className="program-page"><div className="container"><p role="alert">{t.contentUnavailable}</p><Link href="/#packages">{t.programs}</Link></div></main>;
  }

  return (
    <main className="program-page">
      <header className="program-hero energy-flow-host">
        <EnergyFlow variant="ambient" />
        <div className="container">
          <Link className="program-back-link" href="/#packages"><ArrowLeft size={15}/>{t.programs}</Link>
          <div className="eyebrow">{t.healingPrograms}</div>
          <h1 className="serif">{program.title}</h1>
          <p>{program.description}</p>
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
        <div className="program-bottom-cta"><Link className="btn btn-primary" href={`/book?package=${slug}`}>{t.bookHealing}<ArrowRight size={15}/></Link></div>
      </div>
    </main>
  );
}
