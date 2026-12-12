export type Theme =
  | "sage"
  | "nature-zen"
  | "spiritual-aura"
  | "modern-luxury"
  | "pure-wellness"
  | "earth-harmony"
  | "cosmic-energy"
  | "night";

export const ALL_THEMES: Theme[] = [
  "sage",
  "nature-zen",
  "spiritual-aura",
  "modern-luxury",
  "pure-wellness",
  "earth-harmony",
  "cosmic-energy",
  "night",
];

export const NIGHT_THEMES: Theme[] = ["night"];

export const DEFAULT_THEME: Theme = "modern-luxury";

export interface ThemeTokens {
  bg: string;
  surface: string;
  surface2: string;
  ink: string;
  text: string;
  muted: string;
  muted2: string;
  line: string;
  line2: string;
  brand: string;
  brandHover: string;
  brandText: string;
  brandSub: string;
  brandShadow: string;
  accent: string;
  accentText: string;
  accentBg: string;
  eyebrow: string;
  emphasis: string;
  markBg: string;
  markColor: string;
  inverse: string;
  inverseText: string;
  inverseMuted: string;
  inverseSoftBg: string;
  inverseLine: string;
  shadow: string;
  shadowSoft: string;
  shadowStrong: string;
  focus: string;
  focusBorder: string;
  focusRing: string;
  navBg: string;
  navBorder: string;
  footerBg: string;
  footerText: string;
  footerMuted: string;
  inputBg: string;
  inputBorder: string;
  inputText: string;
  inputPlaceholder: string;
  chipBg: string;
  chipText: string;
  softBg: string;
  softText: string;
  link: string;
  okBg: string;
  okText: string;
  warnBg: string;
  warnText: string;
  errorText: string;
  gradientA: string;
  gradientB: string;
  gradientC: string;
  gradientD: string;
  gradientE: string;
  coreFrom: string;
  coreTo: string;
  preview1: string;
  preview2: string;
  preview3: string;
  preview4: string;
}

export interface ThemeDefinition {
  id: Theme;
  label: string;
  description: string;
  dark: boolean;
  tokens: ThemeTokens;
}

export interface AdminThemeSettings {
  defaultTheme: Theme;
  availableThemes: Theme[];
}

export const DEFAULT_ADMIN_SETTINGS: AdminThemeSettings = {
  defaultTheme: DEFAULT_THEME,
  availableThemes: ALL_THEMES.slice(),
};

function tokens(overrides: Partial<ThemeTokens>): ThemeTokens {
  return {
    bg: "#fbfaf6",
    surface: "#ffffff",
    surface2: "#f3f5ef",
    ink: "#17352f",
    text: "#3d5149",
    muted: "#63736b",
    muted2: "#63736a",
    line: "#dde5df",
    line2: "#e6ebe7",
    brand: "#315f50",
    brandHover: "#285245",
    brandText: "#ffffff",
    brandSub: "#63746b",
    brandShadow: "rgba(49,95,80,.16)",
    accent: "#c4a45c",
    accentText: "#3e2f0b",
    accentBg: "#f4f0e3",
    eyebrow: "#587568",
    emphasis: "#698d76",
    markBg: "#dce7df",
    markColor: "#4d6956",
    inverse: "#17352f",
    inverseText: "#ffffff",
    inverseMuted: "#c1d0c7",
    inverseSoftBg: "rgba(255,255,255,.06)",
    inverseLine: "rgba(255,255,255,.16)",
    shadow: "rgba(23,53,47,.12)",
    shadowSoft: "rgba(23,53,47,.04)",
    shadowStrong: "rgba(23,53,47,.18)",
    focus: "#c4a45c",
    focusBorder: "#73917e",
    focusRing: "#edf3ef",
    navBg: "rgba(251,250,246,.96)",
    navBorder: "rgba(23,53,47,.08)",
    footerBg: "#10271f",
    footerText: "#dce7e1",
    footerMuted: "#91a69b",
    inputBg: "#ffffff",
    inputBorder: "#dfe6e1",
    inputText: "#344d40",
    inputPlaceholder: "#687a70",
    chipBg: "#edf3ef",
    chipText: "#4d6c58",
    softBg: "#edf3ef",
    softText: "#4d7658",
    link: "#54735f",
    okBg: "#f1f5ef",
    okText: "#4e7058",
    warnBg: "#f7f4e9",
    warnText: "#755b28",
    errorText: "#a54343",
    gradientA: "#f7f5ed",
    gradientB: "#e8eee7",
    gradientC: "#dce7df",
    gradientD: "#edf2eb",
    gradientE: "#f8f6ee",
    coreFrom: "#9fb5a5",
    coreTo: "#e0d0a5",
    preview1: "#315f50",
    preview2: "#c4a45c",
    preview3: "#587568",
    preview4: "#17352f",
    ...overrides,
  };
}



export const THEMES: ThemeDefinition[] = [
  {
    id: "sage",
    label: "AuraLife Sage",
    description: "Calming green and cream for a grounded wellness experience",
    dark: false,
    tokens: tokens({}),
  },
  {
    id: "nature-zen",
    label: "Nature Zen",
    description: "Sage green and cream, inspired by stillness",
    dark: false,
    tokens: tokens({
      bg: "#f4f8f4",
      surface: "#ffffff",
      surface2: "#eef3ee",
      ink: "#2f5240",
      text: "#426050",
      muted: "#5c7365",
      muted2: "#5f7266",
      line: "#d8e6d8",
      line2: "#e4ece4",
      brand: "#587568",
      brandHover: "#4a6357",
      brandText: "#ffffff",
      brandSub: "#5e7567",
      brandShadow: "rgba(88,117,104,.16)",
      accent: "#a3b18a",
      accentText: "#3d4a30",
      accentBg: "#eef3e8",
      eyebrow: "#547360",
      emphasis: "#68816b",
      markBg: "#dcebe0",
      markColor: "#506d5b",
      inverse: "#3a5d48",
      inverseText: "#eef6ee",
      inverseMuted: "#c5d6c9",
      inverseSoftBg: "rgba(255,255,255,.06)",
      inverseLine: "rgba(255,255,255,.14)",
      shadow: "rgba(58,93,72,.12)",
      shadowSoft: "rgba(58,93,72,.04)",
      shadowStrong: "rgba(58,93,72,.18)",
      focus: "#8fb08e",
      focusBorder: "#8fa399",
      focusRing: "#eef3e8",
      navBg: "rgba(244,248,244,.94)",
      navBorder: "rgba(58,93,72,.08)",
      footerBg: "#2d4a3a",
      footerText: "#dcebe0",
      footerMuted: "#a9beb1",
      inputBg: "#ffffff",
      inputBorder: "#d8e6d8",
      inputText: "#3c574a",
      inputPlaceholder: "#64796c",
      chipBg: "#e4ece4",
      chipText: "#4f7058",
      softBg: "#eef3e8",
      softText: "#4a6f5c",
      link: "#4a6f5c",
      okBg: "#eef6ee",
      okText: "#3f7a56",
      warnBg: "#f4eede",
      warnText: "#755b28",
      errorText: "#b5524b",
      gradientA: "#eef6ee",
      gradientB: "#e4f0e8",
      gradientC: "#d8e6d8",
      gradientD: "#eef3e8",
      gradientE: "#f4f8f4",
      coreFrom: "#8fb08e",
      coreTo: "#dcebe0",
      preview1: "#587568",
      preview2: "#a3b18a",
      preview3: "#2f5240",
      preview4: "#d8e6d8",
    }),
  },
  {
    id: "spiritual-aura",
    label: "Spiritual Aura",
    description: "Violet, purple and gold for contemplative wellness",
    dark: false,
    tokens: tokens({
      bg: "#fbf6ff",
      surface: "#ffffff",
      surface2: "#f3ecfa",
      ink: "#4b2e6e",
      text: "#5c3d7a",
      muted: "#765d94",
      muted2: "#776393",
      line: "#eaddf5",
      line2: "#f2ecf8",
      brand: "#7c4fd6",
      brandHover: "#6a3fc0",
      brandText: "#ffffff",
      brandSub: "#6d5187",
      brandShadow: "rgba(124,79,214,.16)",
      accent: "#d4a017",
      accentText: "#5c3d0a",
      accentBg: "#f7eecc",
      eyebrow: "#705388",
      emphasis: "#8650bd",
      markBg: "#eadffe",
      markColor: "#694c93",
      inverse: "#5a2e80",
      inverseText: "#f3eaff",
      inverseMuted: "#d0bcea",
      inverseSoftBg: "rgba(255,255,255,.06)",
      inverseLine: "rgba(255,255,255,.14)",
      shadow: "rgba(90,46,128,.12)",
      shadowSoft: "rgba(90,46,128,.04)",
      shadowStrong: "rgba(90,46,128,.18)",
      focus: "#b066f0",
      focusBorder: "#ad8be0",
      focusRing: "#f2ecf8",
      navBg: "rgba(251,246,255,.94)",
      navBorder: "rgba(90,46,128,.08)",
      footerBg: "#3a1e5c",
      footerText: "#eadffe",
      footerMuted: "#a78ad4",
      inputBg: "#ffffff",
      inputBorder: "#eaddf5",
      inputText: "#523770",
      inputPlaceholder: "#786494",
      chipBg: "#f2ecf8",
      chipText: "#694c93",
      softBg: "#f3ecfa",
      softText: "#805099",
      link: "#7c4fd6",
      okBg: "#f3eaff",
      okText: "#6b4fa0",
      warnBg: "#f9ece4",
      warnText: "#755b28",
      errorText: "#a84949",
      gradientA: "#f3eaff",
      gradientB: "#eadffe",
      gradientC: "#eaddf5",
      gradientD: "#f3ecfa",
      gradientE: "#fbf6ff",
      coreFrom: "#ad8be0",
      coreTo: "#eadffe",
      preview1: "#7c4fd6",
      preview2: "#d4a017",
      preview3: "#4b2e6e",
      preview4: "#eaddf5",
    }),
  },

  {
    id: "modern-luxury",
    label: "Modern Luxury",
    description: "Navy, teal and gold — refined and contemporary",
    dark: false,
    tokens: tokens({
      bg: "#f4f7f9",
      surface: "#ffffff",
      surface2: "#e8eef1",
      ink: "#0f2b46",
      text: "#24415c",
      muted: "#566e7f",
      muted2: "#576e7e",
      line: "#d3dde5",
      line2: "#e3e9ec",
      brand: "#0e5a73",
      brandHover: "#0b4960",
      brandText: "#ffffff",
      brandSub: "#2b6979",
      brandShadow: "rgba(14,90,115,.16)",
      accent: "#c4a45c",
      accentText: "#4d3a0b",
      accentBg: "#f4ead6",
      eyebrow: "#215b6d",
      emphasis: "#39758b",
      markBg: "#d8e6f0",
      markColor: "#28627b",
      inverse: "#12334d",
      inverseText: "#e8f2f8",
      inverseMuted: "#a9c2d0",
      inverseSoftBg: "rgba(255,255,255,.06)",
      inverseLine: "rgba(255,255,255,.14)",
      shadow: "rgba(15,43,70,.12)",
      shadowSoft: "rgba(15,43,70,.04)",
      shadowStrong: "rgba(15,43,70,.18)",
      focus: "#2aa7c2",
      focusBorder: "#4d8aa6",
      focusRing: "#e3e9ec",
      navBg: "rgba(244,247,249,.94)",
      navBorder: "rgba(15,43,70,.08)",
      footerBg: "#12233a",
      footerText: "#d8e6f0",
      footerMuted: "#7fa3b4",
      inputBg: "#ffffff",
      inputBorder: "#d3dde5",
      inputText: "#1e3a55",
      inputPlaceholder: "#5f788a",
      chipBg: "#e3e9ec",
      chipText: "#42627c",
      softBg: "#e8eef1",
      softText: "#2a6f82",
      link: "#0e5a73",
      okBg: "#e3f0f7",
      okText: "#17657a",
      warnBg: "#f4eede",
      warnText: "#755b28",
      errorText: "#a54343",
      gradientA: "#e8f2f8",
      gradientB: "#dceaf1",
      gradientC: "#d3dde5",
      gradientD: "#e8eef1",
      gradientE: "#f4f7f9",
      coreFrom: "#4d8aa6",
      coreTo: "#d8e6f0",
      preview1: "#0e5a73",
      preview2: "#c4a45c",
      preview3: "#0f2b46",
      preview4: "#d3dde5",
    }),
  },
  {
    id: "pure-wellness",
    label: "Pure Wellness",
    description: "Clean white and sky blue",
    dark: false,
    tokens: tokens({
      bg: "#ffffff",
      surface: "#fbfdff",
      surface2: "#f0f7ff",
      ink: "#16324f",
      text: "#2e547a",
      muted: "#587489",
      muted2: "#5a7389",
      line: "#cfe3f0",
      line2: "#dcebf4",
      brand: "#2563eb",
      brandHover: "#1d4ed8",
      brandText: "#ffffff",
      brandSub: "#4b6c8c",
      brandShadow: "rgba(37,99,235,.16)",
      accent: "#7dd3fc",
      accentText: "#0c4a6e",
      accentBg: "#eff6ff",
      eyebrow: "#1d5ca6",
      emphasis: "#2767ad",
      markBg: "#dbeafe",
      markColor: "#285f92",
      inverse: "#264d6e",
      inverseText: "#f0f9ff",
      inverseMuted: "#9dc3db",
      inverseSoftBg: "rgba(255,255,255,.06)",
      inverseLine: "rgba(255,255,255,.14)",
      shadow: "rgba(30,58,138,.12)",
      shadowSoft: "rgba(30,58,138,.04)",
      shadowStrong: "rgba(30,58,138,.18)",
      focus: "#60a5fa",
      focusBorder: "#60a5fa",
      focusRing: "#dcebf4",
      navBg: "rgba(251,252,253,.96)",
      navBorder: "rgba(22,50,79,.08)",
      footerBg: "#1d3a59",
      footerText: "#e3f0fb",
      footerMuted: "#8bb4e1",
      inputBg: "#ffffff",
      inputBorder: "#cfe3f0",
      inputText: "#274a70",
      inputPlaceholder: "#58778e",
      chipBg: "#dcebf4",
      chipText: "#41698d",
      softBg: "#f0f7ff",
      softText: "#2d6fa8",
      link: "#1d5ca6",
      okBg: "#e3f7fb",
      okText: "#17657a",
      warnBg: "#f4eede",
      warnText: "#755b28",
      errorText: "#a54343",
      gradientA: "#f0f9ff",
      gradientB: "#e3f0fb",
      gradientC: "#cfe3f0",
      gradientD: "#f0f7ff",
      gradientE: "#ffffff",
      coreFrom: "#60a5fa",
      coreTo: "#dbeafe",
      preview1: "#3b82f6",
      preview2: "#7dd3fc",
      preview3: "#16324f",
      preview4: "#cfe3f0",
    }),
  },

  {
    id: "earth-harmony",
    label: "Earth Harmony",
    description: "Terracotta, beige and warm brown tones",
    dark: false,
    tokens: tokens({
      bg: "#fbf6f1",
      surface: "#ffffff",
      surface2: "#f4eadd",
      ink: "#5d3a2e",
      text: "#7a4f3e",
      muted: "#815f4c",
      muted2: "#816453",
      line: "#e7d5c8",
      line2: "#efe2d6",
      brand: "#b55531",
      brandHover: "#a24728",
      brandText: "#ffffff",
      brandSub: "#805744",
      brandShadow: "rgba(181,85,49,.16)",
      accent: "#c4a45c",
      accentText: "#5c3d10",
      accentBg: "#f4ead6",
      eyebrow: "#b55531",
      emphasis: "#a94c2a",
      markBg: "#f0dccf",
      markColor: "#78503e",
      inverse: "#7a4f3e",
      inverseText: "#fbeee3",
      inverseMuted: "#ead4c3",
      inverseSoftBg: "rgba(255,255,255,.06)",
      inverseLine: "rgba(255,255,255,.14)",
      shadow: "rgba(93,58,46,.12)",
      shadowSoft: "rgba(93,58,46,.04)",
      shadowStrong: "rgba(93,58,46,.18)",
      focus: "#d07a54",
      focusBorder: "#d07a54",
      focusRing: "#efe2d6",
      navBg: "rgba(251,246,241,.94)",
      navBorder: "rgba(93,58,46,.08)",
      footerBg: "#4a2f23",
      footerText: "#f0dccf",
      footerMuted: "#d3ad99",
      inputBg: "#ffffff",
      inputBorder: "#e7d5c8",
      inputText: "#6d4638",
      inputPlaceholder: "#8d6d5a",
      chipBg: "#efe2d6",
      chipText: "#79533f",
      softBg: "#f4eadd",
      softText: "#8f5036",
      link: "#b55531",
      okBg: "#fbeeeb",
      okText: "#8f5036",
      warnBg: "#f4eede",
      warnText: "#755b28",
      errorText: "#b5524b",
      gradientA: "#fbeee3",
      gradientB: "#f4eadd",
      gradientC: "#e7d5c8",
      gradientD: "#f4eadd",
      gradientE: "#fbf6f1",
      coreFrom: "#d07a54",
      coreTo: "#f0dccf",
      preview1: "#b55531",
      preview2: "#c4a45c",
      preview3: "#5d3a2e",
      preview4: "#e7d5c8",
    }),
  },
  {
    id: "cosmic-energy",
    label: "Cosmic Energy",
    description: "Deep indigo and violet energy",
    dark: false,
    tokens: tokens({
      bg: "#f4f2ff",
      surface: "#ffffff",
      surface2: "#e9e5f7",
      ink: "#3b2a6b",
      text: "#523e86",
      muted: "#725f8d",
      muted2: "#6e608c",
      line: "#ddd8f0",
      line2: "#e9e4f5",
      brand: "#5b3bf0",
      brandHover: "#472cd9",
      brandText: "#ffffff",
      brandSub: "#6d5b9c",
      brandShadow: "rgba(91,59,240,.16)",
      accent: "#b46bf2",
      accentText: "#4d1fa0",
      accentBg: "#efe8ff",
      eyebrow: "#685692",
      emphasis: "#7850b5",
      markBg: "#ddcaff",
      markColor: "#624b89",
      inverse: "#442a78",
      inverseText: "#efeaff",
      inverseMuted: "#c4b8dd",
      inverseSoftBg: "rgba(255,255,255,.06)",
      inverseLine: "rgba(255,255,255,.14)",
      shadow: "rgba(91,59,240,.12)",
      shadowSoft: "rgba(91,59,240,.04)",
      shadowStrong: "rgba(91,59,240,.18)",
      focus: "#a78bfa",
      focusBorder: "#a78bfa",
      focusRing: "#e9e4f5",
      navBg: "rgba(244,242,255,.94)",
      navBorder: "rgba(59,42,107,.08)",
      footerBg: "#2e2252",
      footerText: "#ddcaff",
      footerMuted: "#b4a1db",
      inputBg: "#ffffff",
      inputBorder: "#ddd8f0",
      inputText: "#4a387c",
      inputPlaceholder: "#786998",
      chipBg: "#e9e4f5",
      chipText: "#6d59a8",
      softBg: "#e9e5f7",
      softText: "#6849bf",
      link: "#5b3bf0",
      okBg: "#efeaff",
      okText: "#6b4fa0",
      warnBg: "#f9ece4",
      warnText: "#755b28",
      errorText: "#a84949",
      gradientA: "#efeaff",
      gradientB: "#eadffe",
      gradientC: "#ddd8f0",
      gradientD: "#e9e5f7",
      gradientE: "#f4f2ff",
      coreFrom: "#a78bfa",
      coreTo: "#ddcaff",
      preview1: "#5b3bf0",
      preview2: "#b46bf2",
      preview3: "#3b2a6b",
      preview4: "#ddd8f0",
    }),
  },

  {
    id: "night",
    label: "Night Dark Mode",
    description: "Dark navy, black and charcoal for comfortable nighttime viewing",
    dark: true,
    tokens: tokens({
      bg: "#0b0d14",
      surface: "#12151e",
      surface2: "#1c202c",
      ink: "#e8eaf2",
      text: "#cbd2e0",
      muted: "#8b93a8",
      muted2: "#9ba3b7",
      line: "#232838",
      line2: "#2d3346",
      brand: "#5b8ff9",
      brandHover: "#4479e8",
      brandText: "#0b0d14",
      brandSub: "#9bb3e8",
      brandShadow: "rgba(91,143,249,.16)",
      accent: "#c4a45c",
      accentText: "#f3e7c8",
      accentBg: "#2a2414",
      eyebrow: "#9bb3e8",
      emphasis: "#a78bfa",
      markBg: "#232838",
      markColor: "#9bb3e8",
      inverse: "#1c202c",
      inverseText: "#f0f2f8",
      inverseMuted: "#a9b1c4",
      inverseSoftBg: "rgba(255,255,255,.04)",
      inverseLine: "#333a50",
      shadow: "rgba(0,0,0,.55)",
      shadowSoft: "rgba(0,0,0,.35)",
      shadowStrong: "rgba(0,0,0,.65)",
      focus: "#7aa2f7",
      focusBorder: "#7aa2f7",
      focusRing: "#232838",
      navBg: "#0f111a",
      navBorder: "#1c2130",
      footerBg: "#08090e",
      footerText: "#adb2c8",
      footerMuted: "#9299ad",
      inputBg: "#1c202c",
      inputBorder: "#333a50",
      inputText: "#e8eaf2",
      inputPlaceholder: "#9ca5ba",
      chipBg: "#232838",
      chipText: "#9bb3e8",
      softBg: "#1c202c",
      softText: "#9bb3e8",
      link: "#7aa2f7",
      okBg: "#1e2a23",
      okText: "#5fb07f",
      warnBg: "#2a2414",
      warnText: "#d9a45c",
      errorText: "#df7878",
      gradientA: "#12151e",
      gradientB: "#161a28",
      gradientC: "#232838",
      gradientD: "#1c202c",
      gradientE: "#0b0d14",
      coreFrom: "#7aa2f7",
      coreTo: "#232838",
      preview1: "#5b8ff9",
      preview2: "#c4a45c",
      preview3: "#cbd2e0",
      preview4: "#232838",
    }),
  },
];

export function getThemeDefinition(id: Theme): ThemeDefinition {
  const found = THEMES.find((theme) => theme.id === id);
  return found ?? THEMES[0];
}

function cssVariableName(token: keyof ThemeTokens): string {
  return `--theme-${String(token)
    .replace(/[A-Z]/g, (letter) => `-${letter.toLowerCase()}`)
    .replace(/([a-z])(\d)/g, "$1-$2")}`;
}

export function getThemeCssVariables(theme: Theme): Record<string, string> {
  return Object.fromEntries(
    Object.entries(getThemeDefinition(theme).tokens).map(([name, value]) => [
      cssVariableName(name as keyof ThemeTokens),
      value,
    ]),
  );
}

const serializedThemeVariables = JSON.stringify(
  Object.fromEntries(THEMES.map(({ id }) => [id, getThemeCssVariables(id)])),
);

export const THEME_BOOTSTRAP_SCRIPT = `(()=>{const themes=${serializedThemeVariables};const ids=${JSON.stringify(ALL_THEMES)};let saved=null;let settings=null;try{saved=localStorage.getItem("auralife-theme");const raw=localStorage.getItem("auralife-theme-settings");settings=raw?JSON.parse(raw):null;}catch(error){console.warn("AuraLife theme preference could not be read.",error);}let available=Array.isArray(settings?.availableThemes)?settings.availableThemes.filter((id)=>ids.includes(id)):ids;if(!available.length)available=ids;const preferredDefault=ids.includes(settings?.defaultTheme)&&available.includes(settings.defaultTheme)?settings.defaultTheme:available.includes("${DEFAULT_THEME}")?"${DEFAULT_THEME}":available[0];const theme=ids.includes(saved)&&available.includes(saved)?saved:preferredDefault;document.documentElement.dataset.theme=theme;document.documentElement.style.colorScheme=theme==="night"?"dark":"light";for(const [name,value] of Object.entries(themes[theme]))document.documentElement.style.setProperty(name,value);})();`;

export function isNightTheme(id: Theme): boolean {
  return NIGHT_THEMES.includes(id);
}

export function resolveTheme(
  userPreference: Theme | null,
  adminSettings: AdminThemeSettings | null,
): Theme {
  const configured = adminSettings?.availableThemes?.filter((theme) =>
    ALL_THEMES.includes(theme),
  );
  const available = configured?.length ? configured : ALL_THEMES;
  const defaultTheme =
    adminSettings?.defaultTheme && available.includes(adminSettings.defaultTheme)
      ? adminSettings.defaultTheme
      : available.includes(DEFAULT_THEME)
        ? DEFAULT_THEME
        : available[0];
  if (userPreference && available.includes(userPreference)) {
    return userPreference;
  }
  return defaultTheme;
}

