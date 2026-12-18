"use client";

import { useCallback, useEffect, useMemo, useState } from "react";
import {
  approveTranslation,
  getTranslationDashboard,
  getTranslationGlossary,
  getTranslationLanguages,
  getTranslationResources,
  rejectTranslation,
  saveTranslationResource,
  saveTranslationLanguage,
  type TranslationDashboard,
  type TranslationGlossaryTerm,
  type TranslationLanguage,
  type TranslationResource,
} from "../lib/api";
import "./translation-verification-workspace.css";

const LANGUAGE_NAMES: Record<string, string> = {
  en: "English",
  ta: "Tamil",
  tx: "Tanglish",
  hi: "Hindi",
};

const STATUS_LABELS: Record<string, string> = {
  PENDING_TRANSLATION: "Pending translation",
  TRANSLATED: "Translated",
  PENDING_VERIFICATION: "Pending verification",
  VERIFIED: "Verified",
  REJECTED: "Rejected",
  NEEDS_CORRECTION: "Needs correction",
};

export function TranslationVerificationWorkspace() {
  const [resources, setResources] = useState<TranslationResource[]>([]);
  const [dashboard, setDashboard] = useState<TranslationDashboard | null>(null);
  const [glossary, setGlossary] = useState<TranslationGlossaryTerm[]>([]);
  const [languages, setLanguages] = useState<TranslationLanguage[]>([]);
  const [language, setLanguage] = useState("ta");
  const [moduleName, setModuleName] = useState("");
  const [status, setStatus] = useState("");
  const [search, setSearch] = useState("");
  const [selectedKey, setSelectedKey] = useState("");
  const [draft, setDraft] = useState("");
  const [comment, setComment] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  const load = useCallback(async () => {
    setError("");
    try {
      const [items, summary, terms, supportedLanguages] = await Promise.all([
        getTranslationResources(),
        getTranslationDashboard(),
        getTranslationGlossary(),
        getTranslationLanguages(),
      ]);
      setResources(items);
      setDashboard(summary);
      setGlossary(terms);
      setLanguages(supportedLanguages);
      setSelectedKey((current) => current || items[0]?.translationKey || "");
    } catch (loadError) {
      setError(loadError instanceof Error ? loadError.message : "Translation resources could not be loaded.");
    }
  }, []);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      void load();
    }, 0);
    return () => window.clearTimeout(timer);
  }, [load]);

  const modules = useMemo(
    () => [...new Set(resources.map((resource) => resource.moduleName))].sort(),
    [resources]
  );

  const filtered = useMemo(() => {
    const query = search.trim().toLowerCase();
    return resources.filter((resource) =>
      (!moduleName || resource.moduleName === moduleName)
      && (!status || resource.verificationStatus === status)
      && (!query
        || resource.translationKey.toLowerCase().includes(query)
        || resource.englishSource.toLowerCase().includes(query)
        || Object.values(resource.translations).some((value) => value.toLowerCase().includes(query)))
    );
  }, [moduleName, resources, search, status]);

  const selected = filtered.find((resource) => resource.translationKey === selectedKey)
    || filtered[0]
    || resources.find((resource) => resource.translationKey === selectedKey);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      if (selected) setDraft(selected.translations[language] || "");
      if (selected) setComment(selected.correctionComment || "");
      if (!selected) setComment("");
    }, 0);
    return () => window.clearTimeout(timer);
  }, [language, selected]);

  async function save() {
    if (!selected) return;
    setBusy(true);
    setError("");
    setNotice("");
    try {
      const updated = await saveTranslationResource({
        ...selected,
        translations: { ...selected.translations, [language]: draft },
        translationStatus: "TRANSLATED",
        verificationStatus: "PENDING_VERIFICATION",
      });
      setResources((current) => current.map((resource) =>
        resource.translationKey === updated.translationKey ? updated : resource));
      setNotice(`${LANGUAGE_NAMES[language]} translation saved for verification.`);
      await load();
    } catch (saveError) {
      setError(saveError instanceof Error ? saveError.message : "Translation could not be saved.");
    } finally {
      setBusy(false);
    }
  }

  async function approve() {
    if (!selected) return;
    setBusy(true);
    setError("");
    setNotice("");
    try {
      const updated = await approveTranslation(selected.translationKey, comment);
      setResources((current) => current.map((resource) =>
        resource.translationKey === updated.translationKey ? updated : resource));
      setNotice("Translation approved for production use.");
      await load();
    } catch (actionError) {
      setError(actionError instanceof Error ? actionError.message : "Translation could not be approved.");
    } finally {
      setBusy(false);
    }
  }

  async function reject() {
    if (!selected) return;
    setBusy(true);
    setError("");
    setNotice("");
    try {
      const updated = await rejectTranslation(selected.translationKey, comment);
      setResources((current) => current.map((resource) =>
        resource.translationKey === updated.translationKey ? updated : resource));
      setNotice("Translation rejected.");
      await load();
    } catch (actionError) {
      setError(actionError instanceof Error ? actionError.message : "Translation could not be rejected.");
    } finally {
      setBusy(false);
    }
  }

  async function configureLanguage(locale: string, patch: Partial<TranslationLanguage>) {
    const languageConfig = languages.find((item) => item.locale === locale);
    if (!languageConfig) return;
    setBusy(true);
    setError("");
    setNotice("");
    try {
      const updated = await saveTranslationLanguage({ ...languageConfig, ...patch });
      setLanguages((current) => current.map((item) =>
        item.locale === updated.locale ? updated : item));
      setNotice(`${updated.displayName} language configuration saved.`);
      await load();
    } catch (actionError) {
      setError(actionError instanceof Error
        ? actionError.message
        : "Language configuration could not be saved.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="translation-workspace">
      <div className="translation-workspace-head">
        <div>
          <p className="translation-eyebrow">Localization governance</p>
          <h2>Translation Verification</h2>
          <p>Review source text, translations, terminology, and production approval in one workspace.</p>
        </div>
        <div className="translation-language-select">
          <label htmlFor="translation-language">Language</label>
          <select id="translation-language" value={language} onChange={(event) => setLanguage(event.target.value)}>
            {languages.filter((item) => item.enabled).map((item) =>
              <option key={item.locale} value={item.locale}>{item.displayName}</option>)}
          </select>
        </div>
      </div>

      {error && <div className="translation-alert error">{error}</div>}
      {notice && <div className="translation-alert success">{notice}</div>}

      {dashboard && (
        <section className="translation-summary">
          <div><span>Total keys</span><strong>{dashboard.totalKeys}</strong></div>
          <div><span>Verified</span><strong>{dashboard.verifiedTranslations}</strong></div>
          <div><span>Pending</span><strong>{dashboard.pendingTranslations}</strong></div>
          <div><span>Rejected</span><strong>{dashboard.rejectedTranslations}</strong></div>
          <div><span>Missing</span><strong>{dashboard.missingTranslations}</strong></div>
        </section>
      )}

      <section className="translation-panel">
        <h3>Supported languages</h3>
        <div className="translation-language-config">
          {languages.map((item) =>
            <article key={item.locale}>
              <strong>{item.displayName}</strong>
              <label><input type="checkbox" checked={item.enabled} disabled={busy} onChange={(event) =>
                void configureLanguage(item.locale, { enabled: event.target.checked })} /> Enabled</label>
              <label><input type="radio" name="default-language" checked={item.isDefault} disabled={busy} onChange={() =>
                void configureLanguage(item.locale, { isDefault: true })} /> Default</label>
            </article>)}
        </div>
      </section>

      {dashboard && (
        <section className="translation-panel">
          <h3>Language coverage</h3>
          <div className="translation-coverage-grid">
            {Object.entries(dashboard.languageCoverage).map(([code, value]) =>
              <div key={code}>
                <span>{LANGUAGE_NAMES[code] || code}</span>
                <strong>{value}%</strong>
                <div className="translation-progress"><i style={{ width: `${value}%` }} /></div>
              </div>)}
          </div>
          <div className="translation-module-grid">
            {dashboard.modules.map((module) =>
              <article key={module.moduleName}>
                <strong>{module.moduleName}</strong>
                <span>{module.verifiedKeys}/{module.totalKeys} verified · {module.coverage}%</span>
              </article>)}
          </div>
        </section>
      )}

      <section className="translation-toolbar">
        <label>Search<input value={search} onChange={(event) => setSearch(event.target.value)} placeholder="Key or text" /></label>
        <label>Module<select value={moduleName} onChange={(event) => setModuleName(event.target.value)}>
          <option value="">All modules</option>
          {modules.map((module) => <option key={module}>{module}</option>)}
        </select></label>
        <label>Status<select value={status} onChange={(event) => setStatus(event.target.value)}>
          <option value="">All statuses</option>
          {Object.keys(STATUS_LABELS).map((value) =>
            <option key={value} value={value}>{STATUS_LABELS[value]}</option>)}
        </select></label>
      </section>

      <div className="translation-layout">
        <section className="translation-panel translation-list">
          <h3>Translation keys</h3>
          {filtered.map((resource) =>
            <button
              type="button"
              key={resource.translationKey}
              className={selected?.translationKey === resource.translationKey ? "selected" : ""}
              onClick={() => setSelectedKey(resource.translationKey)}
            >
              <strong>{resource.translationKey}</strong>
              <span>{resource.englishSource}</span>
              <em className={`translation-status ${resource.verificationStatus.toLowerCase()}`}>
                {STATUS_LABELS[resource.verificationStatus] || resource.verificationStatus}
              </em>
            </button>)}
          {!filtered.length && <p className="translation-empty">No translation keys match the filters.</p>}
        </section>

        {selected && (
          <section className="translation-panel translation-editor">
            <div className="translation-editor-head">
              <div>
                <span>{selected.moduleName}</span>
                <h3>{selected.translationKey}</h3>
              </div>
              <em className={`translation-status ${selected.verificationStatus.toLowerCase()}`}>
                {STATUS_LABELS[selected.verificationStatus] || selected.verificationStatus}
              </em>
            </div>
            <div className="translation-comparison">
              <label>English source<textarea readOnly rows={5} value={selected.englishSource} /></label>
              <label>{LANGUAGE_NAMES[language]} translation<textarea rows={5} value={draft} onChange={(event) => setDraft(event.target.value)} /></label>
            </div>
            <div className="translation-preview">
              <span>Preview</span>
              <p>{draft || "Translation preview is empty."}</p>
            </div>
            {(selected.reviewerName || selected.correctionComment) && (
              <div className="translation-review-feedback">
                <span>Latest reviewer feedback</span>
                {selected.reviewerName && <strong>{selected.reviewerName}</strong>}
                {selected.correctionComment
                  ? <p>{selected.correctionComment}</p>
                  : <p>No correction comment was recorded.</p>}
              </div>
            )}
            <label>Correction comment<textarea rows={3} value={comment} onChange={(event) => setComment(event.target.value)} placeholder="Add reviewer feedback" /></label>
            <div className="translation-actions">
              <button type="button" disabled={busy} onClick={() => void save()}>Save for verification</button>
              <button type="button" disabled={busy} onClick={() => void approve()}>Approve</button>
              <button type="button" className="danger" disabled={busy} onClick={() => void reject()}>Reject</button>
            </div>
          </section>
        )}
      </div>

      {dashboard?.qualityIssues.length ? (
        <section className="translation-panel">
          <h3>Automated quality checks</h3>
          <ul className="translation-issues">
            {dashboard.qualityIssues.map((issue) => <li key={issue}>{issue}</li>)}
          </ul>
        </section>
      ) : null}

      <section className="translation-panel">
        <h3>Approved terminology glossary</h3>
        <div className="translation-glossary">
          {glossary.map((term) =>
            <article key={term.termKey}>
              <strong>{term.englishTerm}</strong>
              <span>Tamil: {term.tamilTerm || "—"}</span>
              <span>Hindi: {term.hindiTerm || "—"}</span>
              <span>Tanglish: {term.tanglishTerm || "—"}</span>
            </article>)}
        </div>
      </section>
    </div>
  );
}
