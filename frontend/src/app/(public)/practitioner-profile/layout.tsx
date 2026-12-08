import type { ReactNode } from "react";
import { createPageMetadata } from "../../site-metadata";

export const metadata = createPageMetadata(
  "Practitioner Profile",
  "Read about P. Sri Menatchisundaram’s path from engineering to holistic wellness and the vision behind AuraLife.",
  "/practitioner-profile",
);

export default function PractitionerProfileLayout({ children }: { children: ReactNode }) {
  return children;
}
