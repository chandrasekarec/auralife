import type { ReactNode } from "react";
import { createPageMetadata } from "../../site-metadata";

export const metadata = createPageMetadata(
  "Privacy Notice",
  "Learn how AuraLife uses and retains contact and appointment information submitted through this website.",
  "/privacy",
);

export default function PrivacyLayout({ children }: { children: ReactNode }) {
  return children;
}
