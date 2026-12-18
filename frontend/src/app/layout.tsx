import type { Metadata, Viewport } from "next";
import { Inter, Playfair_Display } from "next/font/google";
import Script from "next/script";
import "./globals.css";
import "./responsive.css";
import { LanguageProvider } from "./language-provider";
import { ThemeProvider } from "./theme-provider";
import { THEME_BOOTSTRAP_SCRIPT } from "./themes";
import { metadataBase } from "./site-metadata";

const inter = Inter({ variable: "--font-inter", subsets: ["latin"] });
const playfair = Playfair_Display({ variable: "--font-playfair", subsets: ["latin"] });

export const viewport: Viewport = {
  width: "device-width",
  initialScale: 1,
  viewportFit: "cover",
};

export const metadata: Metadata = {
  metadataBase,
  title: {
    default: "AuraLife | Complementary Wellness and Pranic Healing",
    template: "%s | AuraLife",
  },
  description: "AuraLife offers complementary Pranic Healing and holistic wellness support in English, Tamil, Hindi and Tanglish.",
  alternates: { canonical: "/" },
  openGraph: {
    title: "AuraLife | Complementary Wellness and Pranic Healing",
    description: "AuraLife offers complementary Pranic Healing and holistic wellness support in English, Tamil, Hindi and Tanglish.",
    url: "/",
    siteName: "AuraLife",
    locale: "en_IN",
    type: "website",
  },
  twitter: {
    card: "summary",
    title: "AuraLife | Complementary Wellness and Pranic Healing",
    description: "AuraLife offers complementary Pranic Healing and holistic wellness support in English, Tamil, Hindi and Tanglish.",
  },
};

export default function RootLayout({ children }: Readonly<{ children: React.ReactNode }>) {
  return (
    <html
      lang="en"
      className={`${inter.variable} ${playfair.variable} h-full antialiased`}
      suppressHydrationWarning
    >
      <head>
        <Script
          id="auralife-theme-bootstrap"
          strategy="beforeInteractive"
          dangerouslySetInnerHTML={{ __html: THEME_BOOTSTRAP_SCRIPT }}
        />
      </head>
      <body className="min-h-full flex flex-col">
        <ThemeProvider>
          <LanguageProvider>{children}</LanguageProvider>
        </ThemeProvider>
      </body>
    </html>
  );
}
