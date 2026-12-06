"use client";

import { ArrowRight, HeartPulse, Droplets, Bone, UsersRound, ChartNoAxesCombined, Brain, Sparkles, Flower2, ShieldCheck } from "lucide-react";
import { LanguageSwitcher, useLanguage } from "./language-provider";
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
      <nav className="nav">
        <div className="container nav-inner">
          <a className="brand" href="#">
            <span className="brand-mark"><Flower2 size={23}/></span>
            <span><span className="brand-name">AuraLife</span><span className="brand-sub">{t.holisticTherapy}</span></span>
          </a>
          <div className="nav-links">
            <a href="#about">{t.about}</a><a href="#packages">{t.programs}</a><a href="#conditions">{t.conditions}</a><a href="#chakra">{t.chakras}</a>
            <Link className="nav-admin" href="/admin">{t.admin}</Link>
            <Link className="btn btn-primary" href="/book">{t.bookHealing} <ArrowRight size={15}/></Link>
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
              <Link className="btn btn-primary" href="/book?package=free-sample">{t.freeSample} <ArrowRight size={16}/></Link>
              <a className="btn btn-outline" href="#packages">{t.explorePrograms}</a>
            </div>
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
                <Link className="card-link" href={`/book?package=${item.slug}`}>{t.selectConfigure} <ArrowRight size={14}/></Link>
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

      <section className="section">
        <div className="container">
          <div className="section-head center"><div className="eyebrow">{t.anonymousStories}</div><h2 className="serif">{t.progressTitle}</h2></div>
          <div className="testimonial-strip">
            {t.testimonials.map(([meta,text])=><article className="quote" key={meta}><ShieldCheck size={20} color="#7e9a86"/><p>&ldquo;{text}&rdquo;</p><div className="quote-meta">{meta}</div></article>)}
          </div>
        </div>
      </section>

      <footer className="footer">
        <div className="container">
          <div className="footer-grid">
            <div><div className="brand-name" style={{color:"#fff"}}>AuraLife</div><p className="muted" style={{maxWidth:390}}>{t.trilingualFooter}</p></div>
            <div><strong>{t.explore}</strong><a href="#packages">{t.programs}</a><a href="#chakra">{t.chakras}</a><Link href="/book">{t.bookHealing}</Link></div>
            <div><strong>{t.practice}</strong><Link href="/admin">{t.healerDashboard}</Link><a href="#">{t.privacy}</a><a href="#">{t.medicalDisclaimer}</a></div>
          </div>
          <p style={{borderTop:"1px solid rgba(255,255,255,.08)",marginTop:36,paddingTop:20,fontSize:11,color:"#91a69b"}}>{t.disclaimer}</p>
        </div>
      </footer>
    </main>
  );
}
