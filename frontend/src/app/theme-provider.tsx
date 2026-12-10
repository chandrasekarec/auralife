"use client";

import {
  createContext,
  useContext,
  useLayoutEffect,
  useSyncExternalStore,
  type ReactNode,
} from "react";
import {
  ALL_THEMES,
  DEFAULT_ADMIN_SETTINGS,
  DEFAULT_THEME,
  getThemeCssVariables,
  isNightTheme,
  resolveTheme,
  type AdminThemeSettings,
  type Theme,
} from "./themes";

const THEME_STORAGE_KEY = "auralife-theme";
const ADMIN_SETTINGS_STORAGE_KEY = "auralife-theme-settings";
const THEME_CHANGE_EVENT = "auralife-theme-change";

interface ThemeContextValue {
  theme: Theme;
  setTheme: (next: Theme) => void;
  themes: readonly Theme[];
  availableThemes: Theme[];
  isDark: boolean;
  adminSettings: AdminThemeSettings;
  setAdminSettings: (next: AdminThemeSettings) => void;
}

interface ThemeSnapshot {
  theme: Theme;
  availableThemes: Theme[];
  isDark: boolean;
  adminSettings: AdminThemeSettings;
}

const ThemeContext = createContext<ThemeContextValue | null>(null);

function subscribeThemeStore(onChange: () => void) {
  window.addEventListener("storage", onChange);
  window.addEventListener(THEME_CHANGE_EVENT, onChange);
  return () => {
    window.removeEventListener("storage", onChange);
    window.removeEventListener(THEME_CHANGE_EVENT, onChange);
  };
}

function readAdminSettings(): AdminThemeSettings {
  try {
    const raw = localStorage.getItem(ADMIN_SETTINGS_STORAGE_KEY);
    if (!raw) return DEFAULT_ADMIN_SETTINGS;
    const parsed: unknown = JSON.parse(raw);
    if (!parsed || typeof parsed !== "object") {
      console.warn("AuraLife theme settings are invalid; using defaults.");
      return DEFAULT_ADMIN_SETTINGS;
    }
    const value = parsed as Record<string, unknown>;
    const availableThemes = Array.isArray(value.availableThemes)
      ? [...new Set(
          value.availableThemes.filter(
            (theme): theme is Theme =>
              typeof theme === "string" && ALL_THEMES.includes(theme as Theme),
          ),
        )]
      : [];
    if (!availableThemes.length) {
      console.warn("AuraLife theme settings contain no available themes; using defaults.");
      return DEFAULT_ADMIN_SETTINGS;
    }

    const defaultTheme =
      typeof value.defaultTheme === "string" &&
      availableThemes.includes(value.defaultTheme as Theme)
        ? (value.defaultTheme as Theme)
        : availableThemes.includes(DEFAULT_THEME)
          ? DEFAULT_THEME
          : availableThemes[0];
    return { defaultTheme, availableThemes };
  } catch (error) {
    console.warn("AuraLife theme settings could not be read; using defaults.", error);
    return DEFAULT_ADMIN_SETTINGS;
  }
}

function readThemeSnapshot(): ThemeSnapshot {
  let raw: string | null = null;
  try {
    raw = localStorage.getItem(THEME_STORAGE_KEY);
  } catch (error) {
    console.warn("AuraLife theme preference could not be read; using the default theme.", error);
  }
  const userPreference =
    raw !== null && ALL_THEMES.includes(raw as Theme) ? (raw as Theme) : null;
  const adminSettings = readAdminSettings();
  const theme = resolveTheme(userPreference, adminSettings);
  return {
    theme,
    availableThemes: adminSettings.availableThemes,
    isDark: isNightTheme(theme),
    adminSettings,
  };
}

function getThemeStoreSnapshot(): string {
  const { theme, availableThemes, isDark, adminSettings } = readThemeSnapshot();
  return JSON.stringify({ theme, availableThemes, isDark, adminSettings });
}

const serverSnapshot = JSON.stringify({
  theme: DEFAULT_THEME,
  availableThemes: ALL_THEMES,
  isDark: isNightTheme(DEFAULT_THEME),
  adminSettings: DEFAULT_ADMIN_SETTINGS,
});

function getServerThemeSnapshot() {
  return serverSnapshot;
}

function applyTheme(theme: Theme) {
  const root = document.documentElement;
  root.dataset.theme = theme;
  root.style.colorScheme = isNightTheme(theme) ? "dark" : "light";
  for (const [name, value] of Object.entries(getThemeCssVariables(theme))) {
    root.style.setProperty(name, value);
  }
}

export function ThemeProvider({ children }: { children: ReactNode }) {
  const snapshot = useSyncExternalStore(
    subscribeThemeStore,
    getThemeStoreSnapshot,
    getServerThemeSnapshot,
  );
  const state = JSON.parse(snapshot) as ThemeSnapshot;

  useLayoutEffect(() => {
    applyTheme(state.theme);
  }, [state.theme]);

  function setTheme(next: Theme) {
    if (!state.availableThemes.includes(next)) return;
    localStorage.setItem(THEME_STORAGE_KEY, next);
    applyTheme(next);
    window.dispatchEvent(new Event(THEME_CHANGE_EVENT));
  }

  function setAdminSettings(next: AdminThemeSettings) {
    const availableThemes = [...new Set(
      next.availableThemes.filter((theme) => ALL_THEMES.includes(theme)),
    )];
    if (!availableThemes.length) {
      throw new Error("At least one theme must remain available.");
    }
    const defaultTheme = availableThemes.includes(next.defaultTheme)
      ? next.defaultTheme
      : availableThemes[0];
    localStorage.setItem(
      ADMIN_SETTINGS_STORAGE_KEY,
      JSON.stringify({ defaultTheme, availableThemes }),
    );
    window.dispatchEvent(new Event(THEME_CHANGE_EVENT));
  }

  return (
    <ThemeContext.Provider
      value={{ ...state, setTheme, themes: ALL_THEMES, setAdminSettings }}
    >
      {children}
    </ThemeContext.Provider>
  );
}

export function useTheme() {
  const context = useContext(ThemeContext);
  if (!context) {
    throw new Error("useTheme must be used within ThemeProvider");
  }
  return context;
}
