import type { ReactNode } from "react";
import { createPageMetadata } from "../../site-metadata";

export const metadata = createPageMetadata(
  "Cancellation Policy",
  "Learn how to contact AuraLife to withdraw, cancel, or reschedule an appointment request.",
  "/cancellation",
);

export default function CancellationLayout({ children }: { children: ReactNode }) {
  return children;
}
