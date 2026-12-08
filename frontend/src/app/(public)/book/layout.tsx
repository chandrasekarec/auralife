import type { ReactNode } from "react";
import { createPageMetadata } from "../../site-metadata";

export const metadata = createPageMetadata(
  "Request an Appointment",
  "Send AuraLife an appointment request. Requests are reviewed by the practice and are not confirmed until scheduled.",
  "/book",
);

export default function BookingLayout({ children }: { children: ReactNode }) {
  return children;
}
