import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { createPageMetadata } from "../../../site-metadata";
import { getHealingSupportCategory, healingSupportCategories } from "../data";
import { HealingSupportCategoryPage } from "../healing-support-components";

type CategoryPageProps = {
  params: Promise<{ category: string }>;
};

export const instant = false;

export function generateStaticParams() {
  return healingSupportCategories.map((category) => ({ category: category.slug }));
}

export async function generateMetadata({ params }: CategoryPageProps): Promise<Metadata> {
  const { category: categorySlug } = await params;
  const category = getHealingSupportCategory(categorySlug);
  if (!category) notFound();

  return createPageMetadata(
    `${category.title} – Healing Support`,
    category.heroDescription,
    `/healing-support/${category.slug}`,
  );
}

export default async function HealingSupportCategoryRoute({ params }: CategoryPageProps) {
  const { category: categorySlug } = await params;
  const category = getHealingSupportCategory(categorySlug);
  if (!category) notFound();

  return <HealingSupportCategoryPage category={category} />;
}
