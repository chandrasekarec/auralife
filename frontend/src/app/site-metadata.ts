import type { Metadata } from "next";
import { publicSiteConfig } from "./public-site-config";

export function createPageMetadata(title: string, description: string, path: string): Metadata {
  return {
    title,
    description,
    alternates: { canonical: path },
    openGraph: {
      title: `${title} | AuraLife`,
      description,
      url: path,
      siteName: "AuraLife",
      type: "website",
    },
    twitter: {
      card: "summary",
      title: `${title} | AuraLife`,
      description,
    },
  };
}

export const metadataBase = new URL(publicSiteConfig.siteUrl);
