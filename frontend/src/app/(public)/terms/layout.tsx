import type { ReactNode } from "react";
import { createPageMetadata } from "../../site-metadata";

export const metadata = createPageMetadata(
  "Terms and Conditions",
  "Read the terms for using AuraLife’s website and requesting complementary wellness support.",
  "/terms",
);

export default function TermsLayout({ children }: { children: ReactNode }) {
  return children;
}
