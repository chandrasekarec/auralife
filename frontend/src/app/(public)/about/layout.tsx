import type { Metadata } from "next";
import type { ReactNode } from "react";

export const metadata: Metadata = {
  title: "About AuraLife | Holistic Wellness and Pranic Healing",
  description: "Learn about AuraLife’s vision, values, and complementary Pranic Healing approach to holistic well-being.",
};

export default function AboutLayout({ children }: { children: ReactNode }) {
  return children;
}
