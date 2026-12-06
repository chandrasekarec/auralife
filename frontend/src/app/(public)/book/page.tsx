"use client";

import { useState, useSyncExternalStore } from "react";
import { ArrowLeft, Mic, UploadCloud, CheckCircle2, UserRound } from "lucide-react";
import { LanguageSwitcher, useLanguage } from "../../language-provider";
import Link from "next/link";

const conditionKeys=["Diabetes","Heart blockage","Knee & joint pain","Leg swelling","Migraine","Stress / anxiety","Insomnia","Financial stress","ADHD","Addiction recovery"];

function subscribeToUrl(onChange:()=>void) {
  window.addEventListener("popstate",onChange);
  return ()=>window.removeEventListener("popstate",onChange);
}

function getPackageSlug() {
  return new URLSearchParams(window.location.search).get("package")||"";
}

export default function BookingPage(){
  const { language, t } = useLanguage();
  const [selected,setSelected]=useState<string[]>([]);
  const [submitted,setSubmitted]=useState(false);
  const [listening,setListening]=useState(false);
  const slug=useSyncExternalStore(subscribeToUrl,getPackageSlug,()=>"");
  const packageSlugs=["diabetes","cardiac-bypass-support","knee-joint-pain","parental-couple","financial-healing","adhd-addiction"];
  const packageIndex=packageSlugs.indexOf(slug);
  const packageName=slug==="free-sample" || !slug ? t.samplePackage : packageIndex>=0 ? t.packageTitles[packageIndex] : slug.replaceAll("-"," ").replace(/\b\w/g,c=>c.toUpperCase());
  function submit(e:React.FormEvent<HTMLFormElement>){
    e.preventDefault();
    const data=new FormData(e.currentTarget);
    const booking={id:`AL-${Date.now().toString().slice(-6)}`,package:packageName,name:data.get("name"),phone:data.get("phone"),age:data.get("age"),location:data.get("location"),conditions:selected,notes:data.get("notes"),medications:data.get("medications"),sessionDate:data.get("sessionDate"),timeZone:data.get("timeZone"),createdAt:new Date().toISOString()};
    const existing=JSON.parse(localStorage.getItem("auralife-bookings")||"[]");
    localStorage.setItem("auralife-bookings",JSON.stringify([booking,...existing]));
    window.dispatchEvent(new Event("auralife-bookings-change"));
    setSubmitted(true);
  }
  function toggleVoice(){
    const SpeechRecognition=(window as unknown as {SpeechRecognition?:new()=>SpeechRecognitionLike;webkitSpeechRecognition?:new()=>SpeechRecognitionLike}).SpeechRecognition||(window as unknown as {SpeechRecognition?:new()=>SpeechRecognitionLike;webkitSpeechRecognition?:new()=>SpeechRecognitionLike}).webkitSpeechRecognition;
    if(!SpeechRecognition){ alert(t.voiceUnsupported); return; }
    const recognition=new SpeechRecognition();
    recognition.lang=language==="ta" || language==="tx" ? "ta-IN" : "en-IN";
    recognition.onstart=()=>setListening(true);
    recognition.onend=()=>setListening(false);
    recognition.onresult=(event:SpeechRecognitionResultEvent)=>{ const text=event.results[0][0].transcript; const notes=document.querySelector<HTMLTextAreaElement>("#notes"); if(notes) notes.value=text; };
    recognition.start();
  }
  if(submitted) return <main className="portal"><div className="portal-success"><CheckCircle2 size={52} color="#58816a"/><h1 className="serif">{t.successTitle}</h1><p>{t.successCopy}</p><Link className="btn btn-primary" href="/">{t.returnHome}</Link></div></main>;
  return <main className="portal">
    <header className="portal-nav"><Link className="brand" href="/"><span className="brand-mark"><UserRound size={20}/></span><span><span className="brand-name">AuraLife</span><span className="brand-sub">{t.setupPortal}</span></span></Link><div style={{display:"flex",alignItems:"center",gap:16}}><LanguageSwitcher/><Link className="back-link" href="/"><ArrowLeft size={16}/> {t.backToWebsite}</Link></div></header>
    <div className="booking-layout">
      <aside className="booking-aside"><div className="eyebrow" style={{color:"#b8caaf"}}>{t.wellnessProfile}</div><h1 className="serif">{t.bookingTitle}</h1><p>{t.bookingCopy}</p><div className="aside-step"><b>1</b><span>{t.personalStep}</span></div><div className="aside-step"><b>2</b><span>{t.conditionsStep}</span></div><div className="aside-step"><b>3</b><span>{t.timeStep}</span></div></aside>
      <form className="booking-form" onSubmit={submit}>
        <div className="form-heading"><div><span className="eyebrow">{t.selectedProgram}</span><h2 className="serif">{packageName}</h2></div><label className="sample-toggle">{t.protocol}<select><option>{t.freeSampleOption}</option><option>{t.sevenSessionOption}</option><option>{t.monthlyOption}</option></select></label></div>
        <div className="form-section"><h3>{t.personalDetails}</h3><div className="field-grid">
          <label>{t.fullName}<input name="name" required placeholder={t.yourName}/></label><label>{t.age}<input name="age" type="number" min="1" max="120" placeholder="e.g. 58"/></label>
          <label>{t.phone}<input name="phone" required type="tel" placeholder="+91 ..."/></label><label>{t.location}<input name="location" placeholder="City, country"/></label>
        </div></div>
        <div className="form-section"><h3>{t.feeling}</h3><p className="form-copy">{t.selectAll}</p><div className="condition-picks">{t.conditionOptions.map((c,index)=><button type="button" key={index} className={selected.includes(conditionKeys[index])?"selected":""} onClick={()=>setSelected(s=>s.includes(conditionKeys[index])?s.filter(x=>x!==conditionKeys[index]):[...s,conditionKeys[index]])}>{selected.includes(conditionKeys[index])?"✓ ":""}{c}</button>)}</div>
          <div className="voice-row"><button type="button" className={listening?"mic listening":"mic"} onClick={toggleVoice}><Mic size={18}/>{listening?t.listening:t.voiceDetails}</button><span>{t.typeBelow}</span></div>
          <textarea id="notes" name="notes" rows={4} placeholder={t.notesPlaceholder}/>
        </div>
        <div className="form-section"><h3>{t.medications}</h3><textarea name="medications" rows={3} placeholder={t.medicinesPlaceholder}/></div>
        <div className="form-section"><h3>{t.preferredTime}</h3><div className="field-grid"><label>{t.date}<input name="sessionDate" type="date" required/></label><label>{t.timeZone}<select name="timeZone"><option>Asia/Kolkata (IST)</option><option>America/New_York (EST)</option><option>Europe/London (GMT)</option><option>Asia/Dubai (GST)</option></select></label></div></div>
        <label className="upload-box"><UploadCloud size={24}/><strong>{t.uploadRecords}</strong><span>{t.fileTypes}</span><input type="file" multiple accept=".pdf,.jpg,.jpeg,.png"/></label>
        <button className="btn btn-primary submit-btn" type="submit">{t.submitSetup} <CheckCircle2 size={17}/></button>
      </form>
    </div>
  </main>;
}

type SpeechRecognitionResultEvent={results:ArrayLike<ArrayLike<{transcript:string}>>};
type SpeechRecognitionLike={lang:string;onstart:()=>void;onend:()=>void;onresult:(event:SpeechRecognitionResultEvent)=>void;start:()=>void};
