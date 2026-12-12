import Link from "next/link";
import { ArrowRight, CalendarDays, Sparkles } from "lucide-react";
import { healingSupportCategories } from "./data";
import { HealingSupportCategoryCard, HealingSupportHealer } from "./healing-support-components";
import styles from "./healing-support.module.css";

export default function HealingSupportPage() {
  return (
    <main className={styles.page}>
      <section className={styles.hero}>
        <div className={styles.heroOrbit} aria-hidden="true" />
        <div className={`container ${styles.heroInner}`}>
          <div className={styles.heroCopy}>
            <p className={styles.eyebrow}><Sparkles size={15} aria-hidden="true" /> Complementary wellness support</p>
            <h1 className="serif">Find the support that feels right for you</h1>
            <p>
              Explore calm, compassionate energy healing support for physical, emotional, mental,
              relational and spiritual wellbeing.
            </p>
            <div className={styles.heroActions}>
              <a className="btn btn-primary" href="#categories">
                Explore Categories <ArrowRight size={16} aria-hidden="true" />
              </a>
              <Link className="btn btn-outline" href="/book">
                Book a Session <CalendarDays size={16} aria-hidden="true" />
              </Link>
            </div>
          </div>
          <div className={styles.heroArt} aria-hidden="true">
            <span /><span /><span />
            <i><Sparkles size={30} /></i>
          </div>
        </div>
      </section>

      <section className={styles.introduction}>
        <div className={`container ${styles.narrow}`}>
          <p className={styles.eyebrow}>A thoughtful path to wellbeing</p>
          <h2 className="serif">Support for the whole of your everyday life</h2>
          <p>
            AuraLife’s Healing Support areas offer a gentle starting point for exploring what you need.
            Every session is personal, respectful and designed to complement your existing healthcare,
            counselling and self-care routines.
          </p>
        </div>
      </section>

      <section className={styles.categoriesSection} id="categories">
        <div className="container">
          <div className={styles.sectionHeading}>
            <p className={styles.eyebrow}>Healing Support categories</p>
            <h2 className="serif">Where would you like to begin?</h2>
            <p>Choose a category to discover eight focused areas of complementary support.</p>
          </div>
          <div className={styles.categoryGrid}>
            {healingSupportCategories.map((category) => (
              <HealingSupportCategoryCard category={category} key={category.slug} />
            ))}
          </div>
        </div>
      </section>

      <HealingSupportHealer />

      <section className={styles.bookingCta}>
        <div className={`container ${styles.bookingCtaInner}`}>
          <div>
            <p className={styles.eyebrow}>Begin with a conversation</p>
            <h2 className="serif">Book a session at your own pace</h2>
            <p>Request an appointment through AuraLife’s existing booking flow and tell us what you would like to explore.</p>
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
            Healing Support is complementary wellness and energy healing support, not medical treatment.
            It does not diagnose or cure diseases and does not replace medical care, mental health care or professional counselling.
          </p>
          <Link href="/wellness-disclaimer">Read the wellness disclaimer <ArrowRight size={14} aria-hidden="true" /></Link>
        </div>
      </section>
    </main>
  );
}
