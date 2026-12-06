"use client";

import { useState } from "react";
import { ArrowRight, HeartPulse, Droplets, Bone, UsersRound, ChartNoAxesCombined, Brain, Sparkles, Flower2, ShieldCheck } from "lucide-react";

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
  const [lang,setLang] = useState("EN");
  return (
    <main>
      <div className="topbar">
        <div className="container topbar-inner">
          <span className="private-note">A private, holistic healing practice</span>
          <div className="language-toggle" aria-label="Language">
            {["EN","தமிழ்","Tanglish"].map((item)=><button key={item} className={lang===item?"active":""} onClick={()=>setLang(item)}>{item}</button>)}
          </div>
        </div>
      </div>
      <nav className="nav">
        <div className="container nav-inner">
          <a className="brand" href="#">
            <span className="brand-mark"><Flower2 size={23}/></span>
            <span><span className="brand-name">AuraLife</span><span className="brand-sub">Holistic Energy Therapy</span></span>
          </a>
          <div className="nav-links">
            <a href="#about">About</a><a href="#packages">Healing Programs</a><a href="#conditions">Conditions</a><a href="#chakra">The 11 Chakras</a>
            <a className="nav-admin" href="/admin">Admin</a>
            <a className="btn btn-primary" href="/book">Book a Healing <ArrowRight size={15}/></a>
          </div>
        </div>
      </nav>

      <section className="hero" id="about">
        <div className="container hero-inner">
          <div>
            <div className="eyebrow">Rooted in Pranic Healing</div>
            <h1 className="serif">Restore balance.<br/><em>Awaken your vitality.</em></h1>
            <p className="hero-copy">A deeply personal approach to physical, emotional and spiritual wellbeing—supporting your body&apos;s natural capacity to heal.</p>
            <div className="hero-actions">
              <a className="btn btn-primary" href="/book?package=free-sample">Try a Free Sample Healing <ArrowRight size={16}/></a>
              <a className="btn btn-outline" href="#packages">Explore healing programs</a>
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
            <div className="eyebrow">Healing programs</div>
            <h2 className="serif">Support for every chapter of wellbeing</h2>
            <p className="muted">Choose a focused program or begin with a complimentary sample session.</p>
          </div>
          <div className="package-grid">
            {packages.map((item)=>{
              const Icon=item.icon;
              return <article className="package-card" key={item.slug}>
                <div className="package-icon" style={{color:item.tone}}><Icon size={21}/></div>
                <h3 className="serif">{item.title}</h3><p>{item.text}</p>
                <a className="card-link" href={`/book?package=${item.slug}`}>Select & configure <ArrowRight size={14}/></a>
              </article>;
            })}
          </div>
        </div>
      </section>

      <section className="section conditions" id="conditions">
        <div className="container condition-layout">
          <div>
            <div className="eyebrow" style={{color:"#b8caaf"}}>Whole-person support</div>
            <h2 className="serif">Conditions we support</h2>
            <p className="muted">Complementary energy support for acute, chronic and emotional wellbeing concerns, alongside conventional medical care.</p>
            <div className="condition-tags">
              {["Diabetes","Heart Support","Knee & Joint Pain","Migraine","Stress & Anxiety","Insomnia","Hypertension","Thyroid","PCOD / PCOS","Cancer Support","Addiction Recovery","Financial Wellbeing"].map(x=><span key={x}>{x}</span>)}
            </div>
          </div>
          <div className="chakra-map" id="chakra">
            {chakras.map(([name,color,label])=><div className="chakra-node" key={name}><i style={{background:color,color}}/><strong style={{fontSize:11}}>{label}</strong></div>)}
          </div>
        </div>
      </section>

      <section className="section">
        <div className="container">
          <div className="section-head center"><div className="eyebrow">Anonymous stories</div><h2 className="serif">Progress that feels personal</h2></div>
          <div className="testimonial-strip">
            {[
              ["Age 58 · Knee & joint pain","I could move more comfortably after several sessions and felt much more hopeful throughout the process."],
              ["Age 42 · Stress & sleep","The sessions gave me a quiet sense of balance. My sleep and ability to cope improved gradually."],
              ["Age 67 · Parental care","My parents felt cared for and we received thoughtful updates after each distance healing session."]
            ].map(([meta,text])=><article className="quote" key={meta}><ShieldCheck size={20} color="#7e9a86"/><p>&ldquo;{text}&rdquo;</p><div className="quote-meta">{meta}</div></article>)}
          </div>
        </div>
      </section>

      <footer className="footer">
        <div className="container">
          <div className="footer-grid">
            <div><div className="brand-name" style={{color:"#fff"}}>AuraLife</div><p className="muted" style={{maxWidth:390}}>A trilingual holistic energy healing practice serving clients in India and worldwide.</p></div>
            <div><strong>Explore</strong><a href="#packages">Healing programs</a><a href="#chakra">11 chakras</a><a href="/book">Book a session</a></div>
            <div><strong>Practice</strong><a href="/admin">Healer dashboard</a><a href="#">Privacy</a><a href="#">Medical disclaimer</a></div>
          </div>
          <p style={{borderTop:"1px solid rgba(255,255,255,.08)",marginTop:36,paddingTop:20,fontSize:11,color:"#91a69b"}}>Holistic complementary care only. It does not replace diagnosis or treatment by a qualified medical professional.</p>
        </div>
      </footer>
    </main>
  );
}
