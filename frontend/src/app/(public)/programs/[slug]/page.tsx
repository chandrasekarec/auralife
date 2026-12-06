import ProgramDetailContent from "./program-detail-content";

export const instant = false;

const programSlugs = [
  "diabetes",
  "cardiac-bypass-support",
  "knee-joint-pain",
  "parental-couple",
  "financial-healing",
  "adhd-addiction",
];

export function generateStaticParams() {
  return programSlugs.map((slug) => ({ slug }));
}

export default async function ProgramDetailsPage({ params }: { params: Promise<{ slug: string }> }) {
  const { slug } = await params;
  return <ProgramDetailContent slug={slug}/>;
}
