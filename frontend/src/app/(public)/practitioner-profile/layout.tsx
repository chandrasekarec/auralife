import type { Metadata } from "next";
import type { ReactNode } from "react";

export const metadata: Metadata = {
  title: "Practitioner Profile | AuraLife",
  description: "Read about P. Sri Menatchisundaram’s path from engineering to holistic wellness and the vision behind AuraLife.",
};

export default function PractitionerProfileLayout({ children }: { children: ReactNode }) {
  return children;
}
