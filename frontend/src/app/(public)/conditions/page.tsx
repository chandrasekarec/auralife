"use client";

import { useEffect, useMemo, useState } from "react";
import Link from "next/link";
import { ArrowRight, Bone, Brain, HeartPulse, Search, Sparkles } from "lucide-react";
import { useLanguage } from "../../language-provider";
import { getConditions, type ApiCondition } from "../../../lib/api";

const conditionIcons: Record<string, typeof Sparkles> = {
  diabetes: HeartPulse,
  "heart-support": HeartPulse,
  "knee-joint-pain": Bone,
  migraine: Brain,
  "stress-anxiety": Sparkles,
  insomnia: Sparkles,
  hypertension: HeartPulse,
  thyroid: Sparkles,
  "pcod-pcos": Sparkles,
  "cancer-support": HeartPulse,
  "addiction-recovery": Brain,
  "financial-wellbeing": Sparkles,
};

export default function ConditionsPage() {
  const { t, language } = useLanguage();
  const locale = language === "tx" ? "tanglish" : language;
  const [query, setQuery] = useState("");
  const [conditions, setConditions] = useState<ApiCondition[]>([]);
  const [loadError, setLoadError] = useState("");

  useEffect(() => {
    let active = true;
    getConditions(locale)
      .then((result) => {
        if (active) {
          setConditions(result);
          setLoadError("");
        }
      })
      .catch(() => {
        if (active) setLoadError("Condition information could not be loaded. Please try again later.");
      });
    return () => { active = false; };
  }, [locale]);

  const visibleConditions = useMemo(() => {
    const normalized = query.trim().toLocaleLowerCase();
    return conditions.filter((condition) => !normalized || condition.name.toLocaleLowerCase().includes(normalized));
  }, [conditions, query]);
  const groupedConditions = useMemo(() => {
    const categories = new Map<string, ApiCondition[]>();
    visibleConditions.forEach((condition) => {
      categories.set(condition.category, [...(categories.get(condition.category) ?? []), condition]);
    });
    return categories;
  }, [visibleConditions]);
  const categoryLabels: Record<string, string> = {
    body: t.conditionCategoryBody,
    health: t.conditionCategoryHealth,
    life: t.conditionCategoryLife,
  };

  return (
    <main className="info-page">
      <section className="info-page-hero">
        <div className="container">
          <span className="eyebrow">{t.wholePerson}</span>
          <h1 className="serif">{t.conditionsTitle}</h1>
          <p>{t.conditionSupportNote}</p>
          <label className="condition-search">
            <Search size={18} aria-hidden="true" />
            <span className="sr-only">{t.conditionSearchLabel}</span>
            <input
              type="search"
              value={query}
              onChange={(event) => setQuery(event.target.value)}
              placeholder={t.conditionSearchPlaceholder}
            />
          </label>
        </div>
      </section>

      <section className="section">
        <div className="container condition-groups">
          {Array.from(groupedConditions, ([category, items]) => {
            return (
              <section className="condition-group" key={category}>
                <h2 className="serif">{categoryLabels[category] ?? category}</h2>
                <div className="condition-page-grid">
                  {items.map((condition) => {
                    const Icon = conditionIcons[condition.slug] ?? Sparkles;
                    return (
                      <article className="info-card condition-page-card" key={condition.slug}>
                        <Icon className="info-card-icon" size={24} aria-hidden="true" />
                        <h3 className="serif">{condition.name}</h3>
                        <p>{condition.description}</p>
                        {condition.programSlug && (
                          <Link className="card-link" href={`/programs/${condition.programSlug}`}>
                            {t.conditionRelatedProgram}<ArrowRight size={14} aria-hidden="true" />
                          </Link>
                        )}
                      </article>
                    );
                  })}
                </div>
              </section>
            );
          })}
          {loadError && <p className="info-empty-state" role="alert">{loadError}</p>}
          {!loadError && visibleConditions.length === 0 && <p className="info-empty-state" role="status">{t.conditionNoResults}</p>}
          <aside className="info-disclaimer">{t.disclaimer}</aside>
          <Link className="btn btn-outline info-program-link" href="/#packages">{t.conditionBrowsePrograms}</Link>
        </div>
      </section>
    </main>
  );
}
