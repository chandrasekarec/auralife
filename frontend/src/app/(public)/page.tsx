"use client";

import { useEffect, useState, type FormEvent } from "react";
import { ArrowRight, HeartPulse, Droplets, Bone, UsersRound, ChartNoAxesCombined, Brain, Sparkles, ShieldCheck } from "lucide-react";
import { useLanguage } from "../language-provider";
import Link from "next/link";
import { getConditions, getFaqs, getPrograms, getTestimonials, submitContact, type ApiCondition, type ApiFaq, type ApiProgram, type ApiTestimonial } from "../../lib/api";

const chakras = [
  ["Crown","#8e7dc1","Crown"],["Forehead","#789ac3","Ajna"],["Throat","#64aab5","Throat"],
  ["Heart","#72a786","Heart"],["Solar","#c8ae68","Solar Plexus"],["Navel","#d3a05d","Navel"],
  ["Sex","#b58a62","Sex"],["Basic","#a66f55","Basic"],["Spleen","#83a17a","Spleen"],
  ["Meng","#b56d79","Meng Mein"],["Heart Back","#649079","Heart Back"],
];

export default function Home() {
  const { t, language } = useLanguage();
  const locale = language === "tx" ? "tanglish" : language;
  const [programs, setPrograms] = useState<ApiProgram[]>([]);
  const [conditions, setConditions] = useState<ApiCondition[]>([]);
  const [faqs, setFaqs] = useState<ApiFaq[]>([]);
  const [testimonials, setTestimonials] = useState<ApiTestimonial[]>([]);
  const [contentError, setContentError] = useState("");
  const [contactStatus, setContactStatus] = useState("");
  const [contactError, setContactError] = useState("");
  const [contactSubmitting, setContactSubmitting] = useState(false);

  useEffect(() => {
    let active = true;
    Promise.all([getPrograms(locale), getConditions(locale), getFaqs("home", locale), getTestimonials(locale)])
      .then(([programResult, conditionResult, faqResult, testimonialResult]) => {
        if (!active) return;
        setPrograms(programResult);
        setConditions(conditionResult);
        setFaqs(faqResult);
        setTestimonials(testimonialResult);
        setContentError("");
      })
      .catch(() => {
        if (active) setContentError("Website content could not be loaded. Please try again later.");
      });
    return () => { active = false; };
  }, [locale]);

  const chakraLabels: Record<string, string> = {
    Crown:t.chakraName[10], Forehead:t.chakraName[9], Throat:t.chakraName[8],
    Heart:t.chakraName[6], "Solar Plexus":t.chakraName[5], Navel:t.chakraName[3],
    Sex:t.chakraName[1], Basic:t.chakraName[0], Spleen:t.chakraName[4],
    "Meng Mein":t.chakraName[2], "Heart Back":t.chakraName[7],
  };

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
      setContactError(error instanceof Error ? error.message : "The message could not be sent. Please try again.");
    } finally {
      setContactSubmitting(false);
    }
  }

  return (
    <main>
      <section className="hero" id="about">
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
            <span className="floating-dot" style={{top:"14%",right:"19%"}}/><span className="floating-dot" style={{bottom:"18%",left:"17%"}}/>
          </div>
        </div>
      </section>

      <section className="section" id="packages">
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
            {programs.length === 0 && <p className="info-empty-state">{contentError || t.programsEmpty}</p>}
          </div>
        </div>
      </section>

      <section className="section conditions" id="conditions">
        <div className="container condition-layout">
          <div>
            <div className="eyebrow" style={{color:"#b8caaf"}}>{t.wholePerson}</div>
            <h2 className="serif">{t.conditionsTitle}</h2>
            <p className="muted">{t.conditionsCopy}</p>
            <div className="condition-tags">{conditions.map((condition) => <span key={condition.slug}>{condition.name}</span>)}</div>
          </div>
          <div className="chakra-map" id="chakra">
            {chakras.map(([name,color,label])=><div className="chakra-node" key={name}><i style={{background:color,color}}/><strong style={{fontSize:11}}>{chakraLabels[label] || label}</strong></div>)}
          </div>
        </div>
        <div className="container home-explore-links">
          <Link className="btn btn-outline" href="/conditions">{t.conditions}<ArrowRight size={15} aria-hidden="true" /></Link>
          <Link className="btn btn-outline" href="/chakras">{t.chakras}<ArrowRight size={15} aria-hidden="true" /></Link>
        </div>
      </section>

      <section className="section home-about-healer" id="healer">
        <div className="container home-copy-block">
          <div className="eyebrow">{t.about}</div>
          <h2 className="serif">{t.healerSectionTitle}</h2>
          <p className="muted">{t.healerSectionCopy}</p>
          <Link className="btn btn-outline" href="/about">{t.about}<ArrowRight size={15} aria-hidden="true" /></Link>
        </div>
      </section>

      <section className="section home-process" id="how-it-works">
        <div className="container">
          <div className="section-head center"><div className="eyebrow">{t.practice}</div><h2 className="serif">{t.howHealingTitle}</h2><p className="muted">{t.howHealingIntro}</p></div>
          <div className="home-step-grid">{t.howHealingSteps.map(([title, copy], index) => <article className="home-step-card" key={title}><span>{index + 1}</span><h3>{title}</h3><p>{copy}</p></article>)}</div>
        </div>
      </section>

      <section className="section home-distance">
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
            {testimonials.map((item)=><article className="quote" key={item.id}><ShieldCheck size={20} color="#7e9a86"/><p>&ldquo;{item.content}&rdquo;</p><div className="quote-meta">{item.displayName || t.anonymousStories}</div></article>)}
            {testimonials.length === 0 && <p className="info-empty-state">{t.noTestimonials}</p>}
          </div>
        </div>
      </section>

      <section className="section home-faq" id="faq">
        <div className="container">
          <div className="section-head center"><div className="eyebrow">{t.clientSupport}</div><h2 className="serif">{t.faqTitle}</h2></div>
          <div className="home-faq-list">{faqs.map((item) => <details key={item.id}><summary>{item.question}</summary><p>{item.answer}</p></details>)}</div>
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
