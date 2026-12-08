import type { Metadata } from "next";
import type { ReactNode } from "react";
import { createPageMetadata } from "../../../site-metadata";

export async function generateMetadata({
  params,
}: {
  params: Promise<{ slug: string }>;
}): Promise<Metadata> {
  const { slug } = await params;
  const programName = slug
    .split("-")
    .map((word) => word.charAt(0).toUpperCase() + word.slice(1))
    .join(" ");
  return createPageMetadata(
    `${programName} Wellness Program`,
    `Learn about AuraLife’s ${programName.toLowerCase()} complementary wellness program.`,
    `/programs/${slug}`,
  );
}

export default function ProgramLayout({ children }: { children: ReactNode }) {
  return children;
}
