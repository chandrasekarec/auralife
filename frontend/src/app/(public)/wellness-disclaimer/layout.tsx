import type { ReactNode } from "react";
import { createPageMetadata } from "../../site-metadata";

export const metadata = createPageMetadata(
  "Wellness Disclaimer",
  "AuraLife offers complementary wellness support, not medical diagnosis, treatment, or advice.",
  "/wellness-disclaimer",
);

export default function WellnessDisclaimerLayout({ children }: { children: ReactNode }) {
  return children;
}
