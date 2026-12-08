import type { ReactNode } from "react";
import { createPageMetadata } from "../../site-metadata";

export const metadata = createPageMetadata(
  "About",
  "Learn about AuraLife’s vision, values, and complementary Pranic Healing approach to holistic well-being.",
  "/about",
);

export default function AboutLayout({ children }: { children: ReactNode }) {
  return children;
}
