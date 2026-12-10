"use client";

import { useEffect, useState, type FormEvent } from "react";
import { ArrowRight, HeartPulse, Droplets, Bone, UsersRound, ChartNoAxesCombined, Brain, Sparkles, ShieldCheck } from "lucide-react";
import { useLanguage } from "../language-provider";
import EnergyFlow from "../energy-flow";
import ChakraEnergyMap from "../chakra-energy-map";
import Link from "next/link";
import {
  getChakras,
  getConditions,
  getFaqs,
  getHealers,
  getPrograms,
  getTestimonials,
  submitContact,
  type ApiChakra,
  type ApiCondition,
  type ApiFaq,
  type ApiHealer,
  type ApiProgram,
  type ApiTestimonial,
} from "../../lib/api";

type HomeContentSection = "programs" | "conditions" | "chakras" | "faqs" | "testimonials" | "healers";

export default function Home() {
  const { t, language } = useLanguage();
  const locale = language === "tx" ? "tanglish" : language;
  const [programs, setPrograms] = useState<ApiProgram[]>([]);
  const [conditions, setConditions] = useState<ApiCondition[]>([]);
  const [chakras, setChakras] = useState<ApiChakra[]>([]);
  const [faqs, setFaqs] = useState<ApiFaq[]>([]);
  const [testimonials, setTestimonials] = useState<ApiTestimonial[]>([]);
  const [healers, setHealers] = useState<ApiHealer[]>([]);
  const [initialContentLoaded, setInitialContentLoaded] = useState(false);
  const [sectionErrors, setSectionErrors] = useState<{ locale: string; sections: Set<HomeContentSection> }>({
    locale: "",
    sections: new Set(),
  });
  const contentLoading = !initialContentLoaded;
  const failedSections = sectionErrors.locale === locale ? sectionErrors.sections : new Set<HomeContentSection>();
  const [contactStatus, setContactStatus] = useState("");
  const [contactError, setContactError] = useState("");
  const [contactSubmitting, setContactSubmitting] = useState(false);

  useEffect(() => {
    let active = true;

    async function loadSection<T>(
      section: HomeContentSection,
      load: Promise<T>,
      save: (result: T) => void,
    ) {
      try {
        const result = await load;
        if (active) {
          save(result);
          setSectionErrors((current) => {
            const sections = new Set(current.locale === locale ? current.sections : []);
            sections.delete(section);
            return { locale, sections };
          });
        }
      } catch {
        if (active) {
          setSectionErrors((current) => ({
            locale,
            sections: new Set(current.locale === locale ? current.sections : []).add(section),
          }));
        }
      }
    }

    void Promise.all([
      loadSection("programs", getPrograms(locale), setPrograms),
      loadSection("conditions", getConditions(locale), setConditions),
      loadSection("chakras", getChakras(locale), setChakras),
      loadSection("faqs", getFaqs("home", locale), setFaqs),
      loadSection("testimonials", getTestimonials(locale), setTestimonials),
      loadSection("healers", getHealers(), setHealers),
    ]).then(() => {
      if (active) setInitialContentLoaded(true);
    });
    return () => { active = false; };
  }, [locale]);

  async function sendContactMessage(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = event.currentTarget;
    if (!form.reportValidity() || contactSubmitting) return;
    const values = new FormData(form);
    setContactError("");
    setContactStatus("");
    setContactSubmitting(true);
    try {
      const result = await submitContact(
        String(values.get("name") ?? ""),
        String(values.get("email") ?? ""),
        String(values.get("message") ?? ""),
      );
      setContactStatus(result.message);
      form.reset();
    } catch (error) {
      setContactError(error instanceof Error ? error.message : "We couldn’t send your message. Please try again.");
    } finally {
      setContactSubmitting(false);
    }
  }

  return (
    <main>
      <section className="hero energy-flow-host" id="about">
        <EnergyFlow variant="hero" />
        <div className="container hero-inner">
          <div>
            <div className="eyebrow">{t.rooted}</div>
            <h1 className="serif">{t.heroTitle}<br/><em>{t.heroAccent}</em></h1>
            <p className="hero-copy">{t.heroCopy}</p>
            <div className="hero-actions">
              <Link className="btn btn-primary" href="/book?package=free-sample">{t.bookingCta}<ArrowRight size={16}/></Link>
              <a className="btn btn-outline" href="#packages">{t.explorePrograms}</a>
            </div>
          </div>
          <div className="chakra-art" aria-label={t.chakraPageCopy}>
            <div className="chakra-ring"/><div className="chakra-ring"/><div className="chakra-ring"/><div className="chakra-core"><Sparkles size={38}/></div>
            <ChakraEnergyMap chakras={chakras} compact />
            <span className="floating-dot" style={{top:"14%",right:"19%"}}/><span className="floating-dot" style={{bottom:"18%",left:"17%"}}/>
          </div>
        </div>
      </section>

      <section className="section energy-flow-host" id="packages">
        <EnergyFlow />
        <div className="container">
          <div className="section-head center">
            <div className="eyebrow">{t.healingPrograms}</div>
            <h2 className="serif">{t.programsTitle}</h2>
            <p className="muted">{t.programsCopy}</p>
          </div>
          <div className="package-grid">
            {programs.map((item)=>{
              const icons: Record<string, typeof Sparkles> = {
                diabetes: Droplets,
                "cardiac-bypass-support": HeartPulse,
                "knee-joint-pain": Bone,
                "parental-couple": UsersRound,
                "financial-healing": ChartNoAxesCombined,
                "adhd-addiction": Brain,
              };
              const Icon=icons[item.slug] ?? Sparkles;
              return <article className="package-card" key={item.slug}>
                <div className="package-icon"><Icon size={21}/></div>
                <h3 className="serif">{item.title}</h3><p>{item.description}</p>
                <Link className="card-link" href={`/programs/${item.slug}`}>{t.programLearnMore} <ArrowRight size={14}/></Link>
              </article>;
            })}
            {programs.length === 0 && <p className="info-empty-state" role="status">
              {contentLoading ? t.contentLoading : failedSections.has("programs") ? t.contentUnavailable : t.programsEmpty}
            </p>}
          </div>
        </div>
      </section>

      <section className="section conditions energy-flow-host" id="conditions">
        <EnergyFlow variant="chakra" />
        <div className="container condition-layout">
          <div>
            <div className="eyebrow" style={{color:"var(--theme-inverse-muted)"}}>{t.wholePerson}</div>
            <h2 className="serif">{t.conditionsTitle}</h2>
            <p className="muted">{t.conditionsCopy}</p>
            <div className="condition-tags">{conditions.map((condition) => <span key={condition.slug}>{condition.name}</span>)}</div>
            {conditions.length === 0 && <p className="info-empty-state" role="status">
              {contentLoading ? t.contentLoading : failedSections.has("conditions") ? t.contentUnavailable : t.contentEmpty}
            </p>}
          </div>
          <div className="chakra-map" id="chakra">
            {chakras.map((chakra) => <div className="chakra-node" key={chakra.slug}>
              <i style={{ backgroundColor: chakra.color, color: chakra.color }} />
              <strong style={{ fontSize: 11 }}>{chakra.name}</strong>
            </div>)}
          </div>
        </div>
        {chakras.length === 0 && <div className="container">
          <p className="info-empty-state" role="status">
            {contentLoading ? t.contentLoading : failedSections.has("chakras") ? t.contentUnavailable : t.contentEmpty}
          </p>
        </div>}
        <div className="container home-explore-links">
          <Link className="btn btn-outline" href="/conditions">{t.conditions}<ArrowRight size={15} aria-hidden="true" /></Link>
          <Link className="btn btn-outline" href="/chakras">{t.chakras}<ArrowRight size={15} aria-hidden="true" /></Link>
        </div>
      </section>

      <section className="section home-about-healer energy-flow-host" id="healer">
        <EnergyFlow variant="quiet" />
        <div className="container home-copy-block">
          <div className="eyebrow">{t.about}</div>
          <h2 className="serif">{healers.length ? healers.map((healer) => healer.displayName).join(", ") : t.healerSectionTitle}</h2>
          <p className="muted">
            {healers.length
              ? healers.map((healer) => healer.biography).filter(Boolean).join(" ") || t.healerSectionCopy
              : failedSections.has("healers") ? t.contentUnavailable : t.healerSectionCopy}
          </p>
          <Link className="btn btn-outline" href="/about">{t.about}<ArrowRight size={15} aria-hidden="true" /></Link>
        </div>
      </section>

      <section className="section home-process energy-flow-host" id="how-it-works">
        <EnergyFlow variant="quiet" />
        <div className="container">
          <div className="section-head center"><div className="eyebrow">{t.practice}</div><h2 className="serif">{t.howHealingTitle}</h2><p className="muted">{t.howHealingIntro}</p></div>
          <div className="home-step-grid">{t.howHealingSteps.map(([title, copy], index) => <article className="home-step-card" key={title}><span>{index + 1}</span><h3>{title}</h3><p>{copy}</p></article>)}</div>
        </div>
      </section>

      <section className="section home-distance energy-flow-host">
        <EnergyFlow variant="distance" />
        <div className="container home-copy-block">
          <div className="eyebrow">{t.onlineSupport}</div>
          <h2 className="serif">{t.distanceTitle}</h2>
          <p className="muted">{t.distanceCopy}</p>
          <Link className="btn btn-outline" href="/book">{t.contactBookingLink} <ArrowRight size={15}/></Link>
        </div>
      </section>

      <section className="section">
        <div className="container">
          <div className="section-head center"><div className="eyebrow">{t.anonymousStories}</div><h2 className="serif">{t.progressTitle}</h2><p className="muted">{t.testimonialsDemoNote}</p></div>
          <div className="testimonial-strip">
            {testimonials.map((item)=><article className="quote" key={item.id}><ShieldCheck size={20} color="var(--theme-soft-text)"/><p>&ldquo;{item.content}&rdquo;</p><div className="quote-meta">{item.displayName || t.anonymousStories}</div></article>)}
            {testimonials.length === 0 && contentLoading && <p className="info-empty-state" role="status">{t.contentLoading}</p>}
            {testimonials.length === 0 && !contentLoading && failedSections.has("testimonials") && <p className="info-empty-state" role="status">{t.contentUnavailable}</p>}
            {testimonials.length === 0 && !contentLoading && !failedSections.has("testimonials") && (
              <article className="quote testimonial-sample" aria-label={t.testimonialSampleLabel}>
                <div className="testimonial-sample-label"><ShieldCheck size={20} color="var(--theme-soft-text)"/><span>{t.testimonialSampleLabel}</span></div>
                <p>&ldquo;{t.testimonialSampleContent}&rdquo;</p>
              </article>
            )}
          </div>
        </div>
      </section>

      <section className="section home-faq" id="faq">
        <div className="container">
          <div className="section-head center"><div className="eyebrow">{t.clientSupport}</div><h2 className="serif">{t.faqTitle}</h2></div>
          <div className="home-faq-list">{faqs.map((item) => <details key={item.id}><summary>{item.question}</summary><p>{item.answer}</p></details>)}</div>
          {faqs.length === 0 && <p className="info-empty-state" role="status">
            {contentLoading ? t.contentLoading : failedSections.has("faqs") ? t.contentUnavailable : t.contentEmpty}
          </p>}
        </div>
      </section>

      <section className="section home-contact" id="contact">
        <div className="container home-contact-card">
          <div>
            <div className="eyebrow">{t.footerContact}</div>
            <h2 className="serif">{t.contactSectionTitle}</h2>
            <p>{t.contactSectionCopy}</p>
            <form className="home-contact-form" onSubmit={sendContactMessage}>
              <label>{t.fullName}<input name="name" required maxLength={160} /></label>
              <label>{t.bookingEmail}<input name="email" type="email" maxLength={254} /></label>
              <label>{t.contactMessageLabel}<textarea name="message" required minLength={10} maxLength={5000} rows={4} /></label>
              <button className="btn btn-primary" type="submit" disabled={contactSubmitting}>{contactSubmitting ? t.contactSubmitting : t.contactSend}<ArrowRight size={15}/></button>
              {contactStatus && <p role="status">{contactStatus}</p>}
              {contactError && <p role="alert">{contactError}</p>}
            </form>
          </div>
        </div>
      </section>

    </main>
  );
}
