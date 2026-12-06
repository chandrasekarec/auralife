"use client";

import { useMemo, useState } from "react";
import Link from "next/link";
import { ArrowRight, Bone, Brain, HeartPulse, Search, Sparkles } from "lucide-react";
import { useLanguage } from "../../language-provider";

const programForCondition: Record<number, string> = {
  0: "diabetes",
  1: "cardiac-bypass-support",
  2: "knee-joint-pain",
  10: "adhd-addiction",
  11: "financial-healing",
};

const conditionGroups = [
  { label: "conditionCategoryBody", indexes: [0, 1, 2] },
  { label: "conditionCategoryHealth", indexes: [3, 6, 7, 8, 9, 10] },
  { label: "conditionCategoryLife", indexes: [4, 5, 11] },
] as const;

const conditionIcons = [HeartPulse, HeartPulse, Bone, Brain, Sparkles, Sparkles, HeartPulse, Sparkles, Sparkles, HeartPulse, Brain, Sparkles];

export default function ConditionsPage() {
  const { t } = useLanguage();
  const [query, setQuery] = useState("");
  const visibleConditions = useMemo(() => {
    const normalized = query.trim().toLocaleLowerCase();
    return new Set(
      t.conditionNames.flatMap((name, index) =>
        !normalized || name.toLocaleLowerCase().includes(normalized) ? [index] : [],
      ),
    );
  }, [query, t.conditionNames]);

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
          {conditionGroups.map((group) => {
            const conditions = group.indexes.filter((index) => visibleConditions.has(index));
            if (!conditions.length) return null;
            return (
              <section className="condition-group" key={group.label}>
                <h2 className="serif">{t[group.label]}</h2>
                <div className="condition-page-grid">
                  {conditions.map((index) => {
                    const Icon = conditionIcons[index];
                    const slug = programForCondition[index];
                    return (
                      <article className="info-card condition-page-card" key={t.conditionNames[index]}>
                        <Icon className="info-card-icon" size={24} aria-hidden="true" />
                        <h3 className="serif">{t.conditionNames[index]}</h3>
                        {slug && (
                          <Link className="card-link" href={`/programs/${slug}`}>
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
          {visibleConditions.size === 0 && <p className="info-empty-state" role="status">{t.conditionNoResults}</p>}
          <aside className="info-disclaimer">{t.disclaimer}</aside>
          <Link className="btn btn-outline info-program-link" href="/#packages">{t.conditionBrowsePrograms}</Link>
        </div>
      </section>
    </main>
  );
}
