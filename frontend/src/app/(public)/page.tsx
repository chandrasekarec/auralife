"use client";

import { useState } from "react";
import { ArrowRight, HeartPulse, Droplets, Bone, UsersRound, ChartNoAxesCombined, Brain, Sparkles, Flower2, Menu, ShieldCheck, X } from "lucide-react";
import { LanguageSwitcher, useLanguage } from "../language-provider";
import Link from "next/link";

const packages = [
  { slug:"diabetes", title:"Diabetes Management", text:"Energetic support for metabolic vitality, aligned alongside medical care.", icon: Droplets, tone:"#72977f" },
  { slug:"cardiac-bypass-support", title:"Cardiac & Heart Support", text:"Specialized cleansing and revitalizing support for cardiovascular wellbeing.", icon: HeartPulse, tone:"#b77974" },
  { slug:"knee-joint-pain", title:"Arthritis & Joint Relief", text:"Support for knee pain, stiffness, leg pain and swelling.", icon: Bone, tone:"#7f9aaa" },
  { slug:"parental-couple", title:"Parental Care from Afar", text:"Compassionate distance healing plans for one or both elderly parents.", icon: UsersRound, tone:"#b5a478" },
  { slug:"financial-healing", title:"Financial & Career Prosperity", text:"Clear abundance blocks and strengthen goals around work and wealth.", icon: ChartNoAxesCombined, tone:"#758f78" },
  { slug:"adhd-addiction", title:"ADHD & Addiction Recovery", text:"Confidential, calming support for focus and long-term recovery.", icon: Brain, tone:"#9a8192" },
];

const chakras = [
  ["Crown","#8e7dc1","Crown"],["Forehead","#789ac3","Ajna"],["Throat","#64aab5","Throat"],
  ["Heart","#72a786","Heart"],["Solar","#c8ae68","Solar Plexus"],["Navel","#d3a05d","Navel"],
  ["Sex","#b58a62","Sex"],["Basic","#a66f55","Basic"],["Spleen","#83a17a","Spleen"],
  ["Meng","#b56d79","Meng Mein"],["Heart Back","#649079","Heart Back"],
];

export default function Home() {
  const { t } = useLanguage();
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const closeMobileMenu = () => setMobileMenuOpen(false);
  const chakraLabels: Record<string, string> = {
    Crown:t.chakraName[10], Forehead:t.chakraName[9], Throat:t.chakraName[8],
    Heart:t.chakraName[6], "Solar Plexus":t.chakraName[5], Navel:t.chakraName[3],
    Sex:t.chakraName[1], Basic:t.chakraName[0], Spleen:t.chakraName[4],
    "Meng Mein":t.chakraName[2], "Heart Back":t.chakraName[7],
  };
  return (
    <main>
      <div className="topbar">
        <div className="container topbar-inner">
          <span className="private-note">{t.privatePractice}</span>
          <LanguageSwitcher/>
        </div>
      </div>
      <nav className="nav" aria-label={t.mainNavigation}>
        <div className="container nav-inner">
          <Link className="brand" href="/">
            <span className="brand-mark"><Flower2 size={23}/></span>
            <span><span className="brand-name">AuraLife</span><span className="brand-sub">{t.holisticTherapy}</span></span>
          </Link>
          <div className="nav-mobile-actions">
            <Link className="btn btn-primary nav-mobile-book" href="/book" aria-label={t.bookHealing}>{t.bookDemoShort}<ArrowRight size={14} aria-hidden="true"/></Link>
            <button
              className="nav-menu-toggle"
              type="button"
              aria-expanded={mobileMenuOpen}
              aria-controls="primary-navigation"
              aria-label={mobileMenuOpen ? t.closeMenu : t.openMenu}
              onClick={() => setMobileMenuOpen((open) => !open)}
            >
              {mobileMenuOpen ? <X size={19}/> : <Menu size={19}/>}
            </button>
          </div>
          <div className={`nav-links${mobileMenuOpen ? " open" : ""}`} id="primary-navigation">
            <a href="#about" aria-label={t.about} onClick={closeMobileMenu}>{t.navAbout}</a>
            <a href="#packages" aria-label={t.programs} onClick={closeMobileMenu}>{t.navPrograms}</a>
            <a href="#conditions" aria-label={t.conditions} onClick={closeMobileMenu}>{t.navConditions}</a>
            <a href="#faq" aria-label={t.faqTitle} onClick={closeMobileMenu}>{t.navFaq}</a>
            <Link href="/login" onClick={closeMobileMenu}>{t.login}</Link>
            <Link className="nav-admin" href="/admin" onClick={closeMobileMenu}>{t.admin}</Link>
            <Link className="btn btn-primary nav-primary" href="/book" aria-label={t.bookHealing} onClick={closeMobileMenu}>{t.navBook}<ArrowRight size={15}/></Link>
          </div>
        </div>
      </nav>

      <section className="hero" id="about">
        <div className="container hero-inner">
          <div>
            <div className="eyebrow">{t.rooted}</div>
            <h1 className="serif">{t.heroTitle}<br/><em>{t.heroAccent}</em></h1>
            <p className="hero-copy">{t.heroCopy}</p>
            <div className="hero-actions">
              <Link className="btn btn-primary" href="/book?package=free-sample">{t.bookingDemoCta}<ArrowRight size={16}/></Link>
              <a className="btn btn-outline" href="#packages">{t.explorePrograms}</a>
            </div>
            <p className="hero-demo-note">{t.bookingDemoNotice}</p>
          </div>
          <div className="chakra-art" aria-label="Illustrative 11 chakra energy field">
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
            {packages.map((item,index)=>{
              const Icon=item.icon;
              return <article className="package-card" key={item.slug}>
                <div className="package-icon" style={{color:item.tone}}><Icon size={21}/></div>
                <h3 className="serif">{t.packageTitles[index]}</h3><p>{t.packageCopy[index]}</p>
                <Link className="card-link" href={`/programs/${item.slug}`}>{t.programLearnMore} <ArrowRight size={14}/></Link>
              </article>;
            })}
          </div>
        </div>
      </section>

      <section className="section conditions" id="conditions">
        <div className="container condition-layout">
          <div>
            <div className="eyebrow" style={{color:"#b8caaf"}}>{t.wholePerson}</div>
            <h2 className="serif">{t.conditionsTitle}</h2>
            <p className="muted">{t.conditionsCopy}</p>
            <div className="condition-tags">
              {t.conditionNames.map(x=><span key={x}>{x}</span>)}
            </div>
          </div>
          <div className="chakra-map" id="chakra">
            {chakras.map(([name,color,label])=><div className="chakra-node" key={name}><i style={{background:color,color}}/><strong style={{fontSize:11}}>{chakraLabels[label] || label}</strong></div>)}
          </div>
        </div>
      </section>

      <section className="section home-about-healer" id="healer">
        <div className="container home-copy-block">
          <div className="eyebrow">{t.about}</div>
          <h2 className="serif">{t.healerSectionTitle}</h2>
          <p className="muted">{t.healerSectionCopy}</p>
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
            {t.testimonials.map(([meta,text])=><article className="quote" key={meta}><ShieldCheck size={20} color="#7e9a86"/><p>&ldquo;{text}&rdquo;</p><div className="quote-meta">{meta}</div></article>)}
          </div>
        </div>
      </section>

      <section className="section home-faq" id="faq">
        <div className="container">
          <div className="section-head center"><div className="eyebrow">{t.clientSupport}</div><h2 className="serif">{t.faqTitle}</h2></div>
          <div className="home-faq-list">{t.homeFaqs.map(([question, answer]) => <details key={question}><summary>{question}</summary><p>{answer}</p></details>)}</div>
        </div>
      </section>

      <section className="section home-contact" id="contact">
        <div className="container home-contact-card">
          <div><div className="eyebrow">{t.footerContact}</div><h2 className="serif">{t.contactSectionTitle}</h2><p>{t.contactSectionCopy}</p></div>
          <Link className="btn btn-primary" href="/book">{t.contactBookingLink} <ArrowRight size={15}/></Link>
        </div>
      </section>

    </main>
  );
}
