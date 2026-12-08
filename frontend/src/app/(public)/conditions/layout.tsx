import type { ReactNode } from "react";
import { createPageMetadata } from "../../site-metadata";

export const metadata = createPageMetadata(
  "Areas of Complementary Support",
  "Explore wellbeing topics where people may seek complementary support. AuraLife does not diagnose or treat medical conditions.",
  "/conditions",
);

export default function ConditionsLayout({ children }: { children: ReactNode }) {
  return children;
}
