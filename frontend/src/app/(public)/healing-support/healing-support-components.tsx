import Image from "next/image";
import Link from "next/link";
import {
  ArrowRight,
  Brain,
  CalendarDays,
  HeartHandshake,
  Leaf,
  Sparkles,
  Users,
} from "lucide-react";
import type { LucideIcon } from "lucide-react";
import { publicSiteConfig } from "../../public-site-config";
import type { HealingSupportCategory } from "./data";
import styles from "./healing-support.module.css";

const categoryIcons: Record<HealingSupportCategory["slug"], LucideIcon> = {
  "physical-wellbeing": Leaf,
  "psychological-wellbeing": HeartHandshake,
  "mental-wellbeing": Brain,
  "relationship-family": Users,
  "spiritual-wellbeing": Sparkles,
};

export function HealingSupportCategoryCard({ category }: { category: HealingSupportCategory }) {
  const Icon = categoryIcons[category.slug];

  return (
    <article className={styles.categoryCard}>
      <div className={styles.categoryImage}>
        <Image
          src={category.image}
          alt={category.imageAlt}
          fill
          sizes="(max-width: 760px) 100vw, (max-width: 1080px) 50vw, 33vw"
        />
        <span className={styles.categoryIcon}><Icon size={21} aria-hidden="true" /></span>
      </div>
      <div className={styles.categoryCardBody}>
        <h3 className="serif">{category.title}</h3>
        <p>{category.shortDescription}</p>
        <Link href={`/healing-support/${category.slug}`} className={styles.textLink}>
          Explore Support <ArrowRight size={15} aria-hidden="true" />
        </Link>
      </div>
    </article>
  );
}

export function HealingSupportCategoryPage({ category }: { category: HealingSupportCategory }) {
  const Icon = categoryIcons[category.slug];

  return (
    <main className={styles.page}>
      <section className={styles.detailHero}>
        <div className={styles.detailHeroGlow} aria-hidden="true" />
        <div className={`container ${styles.detailHeroInner}`}>
          <div className={styles.detailHeroCopy}>
            <p className={styles.eyebrow}><Icon size={15} aria-hidden="true" /> Healing Support</p>
            <h1 className="serif">{category.heroTitle}</h1>
            <p>{category.heroDescription}</p>
            <Link className="btn btn-primary" href="/book">
              Book a Session <CalendarDays size={16} aria-hidden="true" />
            </Link>
          </div>
          <figure className={styles.detailHeroFigure}>
            <Image
              src={category.image}
              alt={category.imageAlt}
              fill
              priority
              sizes="(max-width: 760px) 100vw, 44vw"
            />
          </figure>
        </div>
      </section>

      <section className={styles.detailIntro}>
        <div className={`container ${styles.narrow}`}>
          <p className={styles.eyebrow}>Explore {category.title}</p>
          <h2 className="serif">Support that begins with your needs</h2>
          <p>{category.introduction}</p>
        </div>
      </section>

      <section className={styles.supportSection}>
        <div className="container">
          <div className={styles.supportHeading}>
            <p className={styles.eyebrow}>Eight areas of support</p>
            <h2 className="serif">{category.title} support types</h2>
            <p>Choose the area that most closely reflects what you would like to explore in a session.</p>
          </div>
          <div className={styles.supportGrid}>
            {category.supportTypes.map((supportType, index) => (
              <article className={styles.supportCard} key={supportType.title}>
                <span className={styles.supportNumber}>0{index + 1}</span>
                <h3 className="serif">{supportType.title}</h3>
                <p className={styles.supportIntro}>{supportType.intro}</p>
                <div className={styles.supportBlock}>
                  <h4>Common wellness concerns</h4>
                  <ul>
                    {supportType.concerns.map((concern) => <li key={concern}>{concern}</li>)}
                  </ul>
                </div>
                <div className={styles.supportBlock}>
                  <h4>How support is offered</h4>
                  <p>{category.offering}</p>
                </div>
                <div className={styles.supportBlock}>
                  <h4>What you can expect</h4>
                  <p>{category.expectation}</p>
                </div>
              </article>
            ))}
          </div>
        </div>
      </section>

      <section className={styles.detailCta}>
        <div className={`container ${styles.detailCtaInner}`}>
          <div>
            <p className={styles.eyebrow}>Your pace, your priorities</p>
            <h2 className="serif">Ready to explore {category.title.toLowerCase()} support?</h2>
            <p>Request a session through AuraLife’s existing booking flow and share the area you would like to discuss.</p>
          </div>
          <Link className="btn btn-primary" href="/book">
            Book a Session <ArrowRight size={16} aria-hidden="true" />
          </Link>
        </div>
      </section>

      <section className={styles.disclaimer}>
        <div className={`container ${styles.disclaimerInner}`}>
          <span aria-hidden="true">i</span>
          <p>
            AuraLife offers complementary wellness and energy healing support. These services are not medical treatment,
            diagnosis or a replacement for medical care, mental health care or professional counselling.
          </p>
          <Link href="/wellness-disclaimer">Read the wellness disclaimer <ArrowRight size={14} aria-hidden="true" /></Link>
        </div>
      </section>
    </main>
  );
}

export function HealingSupportHealer() {
  const { practitioner } = publicSiteConfig;

  return (
    <section className={styles.healerSection}>
      <div className={`container ${styles.healerInner}`}>
        <div className={styles.healerPortrait} aria-hidden="true">
          <span>{practitioner.name.split(" ").map((part) => part[0]).slice(0, 2).join("")}</span>
        </div>
        <div className={styles.healerCopy}>
          <p className={styles.eyebrow}>Meet Your Healer</p>
          <h2 className="serif">{practitioner.name}</h2>
          <p className={styles.healerRole}>{practitioner.role}</p>
          <p>
            A compassionate, respectful approach to complementary wellness support—meeting each person with
            attention, clarity and care.
          </p>
          <Link className={styles.textLink} href="/practitioner-profile">
            Learn about your practitioner <ArrowRight size={15} aria-hidden="true" />
          </Link>
        </div>
      </div>
    </section>
  );
}
