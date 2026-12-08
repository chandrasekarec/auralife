"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { ArrowRight } from "lucide-react";
import { useLanguage } from "../../language-provider";
import { getChakras, type ApiChakra } from "../../../lib/api";

export default function ChakrasPage() {
  const { t, language } = useLanguage();
  const locale = language === "tx" ? "tanglish" : language;
  const [selected, setSelected] = useState(0);
  const [chakras, setChakras] = useState<ApiChakra[]>([]);
  const [loadError, setLoadError] = useState<{ locale: string; message: string } | null>(null);
  const [loadedLocale, setLoadedLocale] = useState<string | null>(null);
  const loading = loadedLocale !== locale;
  const currentChakras = loading ? [] : chakras;
  const currentError = loadError?.locale === locale ? loadError.message : "";

  useEffect(() => {
    let active = true;
    getChakras(locale)
      .then((result) => {
        if (active) {
          setChakras(result);
          setSelected(0);
          setLoadError(null);
        }
      })
      .catch(() => {
        if (active) setLoadError({ locale, message: t.contentUnavailable });
      })
      .finally(() => {
        if (active) setLoadedLocale(locale);
      });
    return () => { active = false; };
  }, [locale, t.contentUnavailable]);

  const selectedChakra = currentChakras[selected];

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
            {currentChakras.map((chakra, index) => (
              <button
                className={`chakra-choice${selected === index ? " selected" : ""}`}
                type="button"
                key={chakra.slug}
                aria-pressed={selected === index}
                onClick={() => setSelected(index)}
              >
                <span className="chakra-choice-dot" style={{ backgroundColor: chakra.color }} aria-hidden="true" />
                <span>{chakra.name}</span>
              </button>
            ))}
          </div>
          {selectedChakra && <article className="chakra-detail-card" aria-live="polite">
            <span className="eyebrow">{t.chakraPanelTitle}</span>
            <span className="chakra-detail-dot" style={{ backgroundColor: selectedChakra.color }} aria-hidden="true" />
            <h2 className="serif">{selectedChakra.name}</h2>
            {selectedChakra.location && <p><strong>{selectedChakra.location}</strong></p>}
            <p>{selectedChakra.description}</p>
            <p className="info-disclaimer">{t.disclaimer}</p>
            <Link className="btn btn-primary" href="/book">{t.bookingCta}<ArrowRight size={16} aria-hidden="true" /></Link>
          </article>}
          {currentError && <p className="info-empty-state" role="alert">{currentError}</p>}
          {loading && <p className="info-empty-state" role="status">{t.contentLoading}</p>}
          {!loading && !currentError && currentChakras.length === 0 && (
            <p className="info-empty-state" role="status">{t.contentEmpty}</p>
          )}
        </div>
      </section>
    </main>
  );
}
