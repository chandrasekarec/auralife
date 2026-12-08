import type { Metadata } from "next";
import { Inter, Playfair_Display } from "next/font/google";
import "./globals.css";
import { LanguageProvider } from "./language-provider";
import { metadataBase } from "./site-metadata";

const inter = Inter({ variable: "--font-inter", subsets: ["latin"] });
const playfair = Playfair_Display({ variable: "--font-playfair", subsets: ["latin"] });

export const metadata: Metadata = {
  metadataBase,
  title: {
    default: "AuraLife | Complementary Wellness and Pranic Healing",
    template: "%s | AuraLife",
  },
  description: "AuraLife offers complementary Pranic Healing and holistic wellness support in English, Tamil and Tanglish.",
  alternates: { canonical: "/" },
  openGraph: {
    title: "AuraLife | Complementary Wellness and Pranic Healing",
    description: "AuraLife offers complementary Pranic Healing and holistic wellness support in English, Tamil and Tanglish.",
    url: "/",
    siteName: "AuraLife",
    locale: "en_IN",
    type: "website",
  },
  twitter: {
    card: "summary",
    title: "AuraLife | Complementary Wellness and Pranic Healing",
    description: "AuraLife offers complementary Pranic Healing and holistic wellness support in English, Tamil and Tanglish.",
  },
};

export default function RootLayout({ children }: Readonly<{ children: React.ReactNode }>) {
  return (
    <html lang="en" className={`${inter.variable} ${playfair.variable} h-full antialiased`}>
      <body className="min-h-full flex flex-col">
        <LanguageProvider>{children}</LanguageProvider>
      </body>
    </html>
  );
}
