import type { ReactNode } from "react";
import { createPageMetadata } from "../../site-metadata";

export const metadata = createPageMetadata(
  "The 11 Chakras",
  "Explore AuraLife’s illustrative 11-chakra model for wellness education, not medical assessment.",
  "/chakras",
);

export default function ChakrasLayout({ children }: { children: ReactNode }) {
  return children;
}
