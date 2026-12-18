"use client";

import {
  createContext,
  useContext,
  useEffect,
  useState,
  useSyncExternalStore,
  type ReactNode,
} from "react";
import { languageNames, translations, type Language } from "./i18n";
import { getPublicTranslations } from "../lib/api";

type LanguageContextValue = {
  language: Language;
  setLanguage: (language: Language) => void;
  t: (typeof translations)["en"];
};

const LanguageContext = createContext<LanguageContextValue | null>(null);

function subscribeLanguage(onChange: () => void) {
  window.addEventListener("storage", onChange);
  window.addEventListener("auralife-language-change", onChange);
  return () => {
    window.removeEventListener("storage", onChange);
    window.removeEventListener("auralife-language-change", onChange);
  };
}

function getLanguageSnapshot(): Language {
  const saved = localStorage.getItem("auralife-language");
  return saved === "ta" || saved === "tx" || saved === "hi" ? saved : "en";
}

function getServerLanguageSnapshot(): Language {
  return "en";
}

export function LanguageProvider({ children }: { children: ReactNode }) {
  const language = useSyncExternalStore(subscribeLanguage, getLanguageSnapshot, getServerLanguageSnapshot);
  const [verifiedTranslations, setVerifiedTranslations] = useState<Record<string, string>>({});

  useEffect(() => {
    document.documentElement.lang = language === "ta"
      ? "ta"
      : language === "tx"
        ? "ta-Latn"
        : language === "hi"
          ? "hi"
          : "en";
  }, [language]);

  useEffect(() => {
    let active = true;
    const timer = window.setTimeout(() => {
      void getPublicTranslations(language).then((resource) => {
        if (active) setVerifiedTranslations(resource);
      }).catch((error: unknown) => {
        console.error("Verified translations could not be loaded.", error);
        if (active) setVerifiedTranslations({});
      });
    }, 0);
    return () => {
      active = false;
      window.clearTimeout(timer);
    };
  }, [language]);

  const localizedTranslations = {
    ...translations[language],
    ...verifiedTranslations,
  } as (typeof translations)["en"];

  function setLanguage(next: Language) {
    localStorage.setItem("auralife-language", next);
    window.dispatchEvent(new Event("auralife-language-change"));
  }

  return (
    <LanguageContext.Provider
      value={{
        language,
        setLanguage,
        t: localizedTranslations,
      }}
    >
      {children}
    </LanguageContext.Provider>
  );
}

export function useLanguage() {
  const context = useContext(LanguageContext);
  if (!context) throw new Error("useLanguage must be used within LanguageProvider");
  return context;
}

export function LanguageSwitcher() {
  const { language, setLanguage, t } = useLanguage();
  return (
    <div className="language-toggle" aria-label={t.languageSelectLabel}>
      {(Object.keys(languageNames) as Language[]).map((code) => (
        <button
          key={code}
          type="button"
          className={language === code ? "active" : ""}
          aria-pressed={language === code}
          onClick={() => setLanguage(code)}
        >
          {languageNames[code]}
        </button>
      ))}
    </div>
  );
}
