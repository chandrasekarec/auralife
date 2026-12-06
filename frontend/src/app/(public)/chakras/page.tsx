"use client";

import { useState } from "react";
import Link from "next/link";
import { ArrowRight } from "lucide-react";
import { useLanguage } from "../../language-provider";

const chakraColors = ["#a66f55", "#b58a62", "#b56d79", "#d3a05d", "#83a17a", "#c8ae68", "#72a786", "#649079", "#64aab5", "#789ac3", "#8e7dc1"];

export default function ChakrasPage() {
  const { t } = useLanguage();
  const [selected, setSelected] = useState(0);

  return (
    <main className="info-page">
      <section className="info-page-hero">
        <div className="container">
          <span className="eyebrow">{t.chakras}</span>
          <h1 className="serif">{t.chakraPageTitle}</h1>
          <p>{t.chakraPageCopy}</p>
        </div>
      </section>

      <section className="section">
        <div className="container chakra-explorer">
          <div className="chakra-explorer-list" aria-label={t.chakraSelectPrompt}>
            {t.chakraName.map((name, index) => (
              <button
                className={`chakra-choice${selected === index ? " selected" : ""}`}
                type="button"
                key={name}
                aria-pressed={selected === index}
                onClick={() => setSelected(index)}
              >
                <span className="chakra-choice-dot" style={{ backgroundColor: chakraColors[index] }} aria-hidden="true" />
                <span>{name}</span>
              </button>
            ))}
          </div>
          <article className="chakra-detail-card" aria-live="polite">
            <span className="eyebrow">{t.chakraPanelTitle}</span>
            <span className="chakra-detail-dot" style={{ backgroundColor: chakraColors[selected] }} aria-hidden="true" />
            <h2 className="serif">{t.chakraName[selected]}</h2>
            <p>{t.chakraDescriptions[selected]}</p>
            <p className="info-disclaimer">{t.disclaimer}</p>
            <Link className="btn btn-primary" href="/book">{t.bookingDemoCta}<ArrowRight size={16} aria-hidden="true" /></Link>
            <small className="hero-demo-note">{t.bookingDemoNotice}</small>
          </article>
        </div>
      </section>
    </main>
  );
}
