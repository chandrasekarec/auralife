"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { ArrowRight } from "lucide-react";
import { useLanguage } from "../../language-provider";
import { getChakras, type ApiChakra } from "../../../lib/api";
import EnergyFlow from "../../energy-flow";
import ChakraVisualization, { type ChakraBodyView } from "../../chakra-visualization";
import { getChakraCenters, type ChakraCenterId, chakraVisualizationCopy } from "../../chakra-visualization-data";

export default function ChakrasPage() {
  const { t, language } = useLanguage();
  const locale = language === "tx" ? "tanglish" : language;
  const [selectedCenterId, setSelectedCenterId] = useState<ChakraCenterId>("heart");
  const [bodyView, setBodyView] = useState<ChakraBodyView>("front");
  const [chakras, setChakras] = useState<ApiChakra[]>([]);
  const [loadError, setLoadError] = useState<{ locale: string; message: string } | null>(null);
  const [loadedLocale, setLoadedLocale] = useState<string | null>(null);
  const loading = loadedLocale !== locale;
  const currentChakras = loading ? [] : chakras;
  const currentError = loadError?.locale === locale ? loadError.message : "";
  const centers = getChakraCenters(language);
  const copy = chakraVisualizationCopy[language];
  const selectedCenter = centers.find((center) => center.id === selectedCenterId) ?? centers[0];

  useEffect(() => {
    let active = true;
    getChakras(locale)
      .then((result) => {
        if (active) {
          setChakras(result);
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

  return (
    <main className="info-page chakra-page">
      <section className="chakra-cosmic-section energy-flow-host">
        <EnergyFlow variant="chakra" />
        <div className="container chakra-cosmic-container">
          <header className="chakra-cosmic-heading">
            <span className="eyebrow">{t.chakras} · {t.conditionsTitle}</span>
            <h1 className="serif">{t.chakraPageTitle}</h1>
            <p>{t.chakraPageCopy}</p>
          </header>

          <div className="chakra-cosmic-layout">
            <div className="chakra-cosmic-map-stage">
              <ChakraVisualization
                centers={centers}
                selectedId={selectedCenterId}
                view={bodyView}
                frontLabel={copy.front}
                backLabel={copy.back}
                sceneLabel={copy.sceneLabel}
                onSelect={setSelectedCenterId}
                onViewChange={setBodyView}
              />
            </div>

            {selectedCenter && (
              <article key={selectedCenter.id} className="chakra-detail-card chakra-detail-card--cosmic" aria-live="polite">
                <span className="eyebrow">{t.chakraPanelTitle}</span>
                <span className="chakra-detail-dot chakra-detail-dot--cosmic" style={{ backgroundColor: selectedCenter.color, color: selectedCenter.color }} aria-hidden="true" />
                <h2 className="serif">{selectedCenter.name}</h2>
                <dl className="chakra-fact-grid">
                  <div><dt>{copy.sanskrit}</dt><dd>{selectedCenter.sanskritName}</dd></div>
                  <div><dt>{copy.location}</dt><dd>{selectedCenter.location}</dd></div>
                  <div><dt>{copy.color}</dt><dd><span className="chakra-color-swatch" style={{ backgroundColor: selectedCenter.color }} aria-hidden="true" />{selectedCenter.colorName}</dd></div>
                  <div><dt>{copy.meaning}</dt><dd>{selectedCenter.symbolicMeaning}</dd></div>
                  <div><dt>{copy.reflection}</dt><dd>{selectedCenter.wellnessReflection}</dd></div>
                </dl>
                <p className="chakra-model-note">{copy.note}</p>
                <p className="info-disclaimer">{t.disclaimer}</p>
                <Link className="btn btn-primary" href="/book">{t.bookingCta}<ArrowRight size={16} aria-hidden="true" /></Link>
              </article>
            )}

            <nav className="chakra-bottom-nav" aria-label={t.chakraSelectPrompt}>
              {centers.slice().reverse().map((center) => (
                <button
                  className={`chakra-bottom-choice${selectedCenterId === center.id ? " selected" : ""}`}
                  key={center.id}
                  type="button"
                  aria-pressed={selectedCenterId === center.id}
                  onClick={() => setSelectedCenterId(center.id)}
                  onFocus={() => setSelectedCenterId(center.id)}
                >
                  <span style={{ backgroundColor: center.color, color: center.color }} aria-hidden="true" />
                  {center.name}
                </button>
              ))}
            </nav>
          </div>

          {currentError && <p className="info-empty-state" role="alert">{currentError}</p>}
          {loading && <p className="info-empty-state" role="status">{t.contentLoading}</p>}
          {!loading && !currentError && currentChakras.length === 0 && (
            <p className="info-empty-state" role="status">{t.contentEmpty}</p>
          )}

          {currentChakras.length > 0 && (
            <details className="chakra-api-archive">
              <summary>{copy.archiveTitle}</summary>
              <p>{copy.archiveHint}</p>
              <div className="chakra-api-archive__records">
                {currentChakras.map((chakra) => (
                  <article key={chakra.slug}>
                    <h2>{chakra.name}</h2>
                    {chakra.location && <p><strong>{chakra.location}</strong></p>}
                    <p>{chakra.description}</p>
                  </article>
                ))}
              </div>
            </details>
          )}
        </div>
      </section>
    </main>
  );
}
