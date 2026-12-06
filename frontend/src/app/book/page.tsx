"use client";

import { useEffect, useState } from "react";
import { ArrowLeft, Mic, UploadCloud, CheckCircle2, CalendarDays, UserRound } from "lucide-react";

const conditions=["Diabetes","Heart blockage","Knee & joint pain","Leg swelling","Migraine","Stress / anxiety","Insomnia","Financial stress","ADHD","Addiction recovery"];

export default function BookingPage(){
  const [selected,setSelected]=useState<string[]>([]);
  const [submitted,setSubmitted]=useState(false);
  const [listening,setListening]=useState(false);
  const [packageName,setPackageName]=useState("Free sample healing");
  useEffect(()=>{ const p=new URLSearchParams(window.location.search).get("package"); if(p) setPackageName(p.replaceAll("-"," ").replace(/\b\w/g,c=>c.toUpperCase())); },[]);
  function submit(e:React.FormEvent<HTMLFormElement>){
    e.preventDefault();
    const data=new FormData(e.currentTarget);
    const booking={id:`AL-${Date.now().toString().slice(-6)}`,package:packageName,name:data.get("name"),phone:data.get("phone"),age:data.get("age"),conditions,notes:data.get("notes"),createdAt:new Date().toISOString()};
    const existing=JSON.parse(localStorage.getItem("auralife-bookings")||"[]");
    localStorage.setItem("auralife-bookings",JSON.stringify([booking,...existing]));
    setSubmitted(true);
  }
  function toggleVoice(){
    const SpeechRecognition=(window as unknown as {SpeechRecognition?:new()=>SpeechRecognitionLike;webkitSpeechRecognition?:new()=>SpeechRecognitionLike}).SpeechRecognition||(window as unknown as {SpeechRecognition?:new()=>SpeechRecognitionLike;webkitSpeechRecognition?:new()=>SpeechRecognitionLike}).webkitSpeechRecognition;
    if(!SpeechRecognition){ alert("Voice recognition is not supported in this browser. Please use Chrome or Edge."); return; }
    const recognition=new SpeechRecognition();
    recognition.lang="en-IN";
    recognition.onstart=()=>setListening(true);
    recognition.onend=()=>setListening(false);
    recognition.onresult=(event:SpeechRecognitionResultEvent)=>{ const text=event.results[0][0].transcript; const notes=document.querySelector<HTMLTextAreaElement>("#notes"); if(notes) notes.value=text; };
    recognition.start();
  }
  if(submitted) return <main className="portal"><div className="portal-success"><CheckCircle2 size={52} color="#58816a"/><h1 className="serif">Your healing journey has begun</h1><p>Your private booking is recorded. The healer will contact you to confirm the session.</p><a className="btn btn-primary" href="/">Return to home</a></div></main>;
  return <main className="portal">
    <header className="portal-nav"><a className="brand" href="/"><span className="brand-mark"><UserRound size={20}/></span><span><span className="brand-name">AuraLife</span><span className="brand-sub">Healing setup portal</span></span></a><a className="back-link" href="/"><ArrowLeft size={16}/> Back to website</a></header>
    <div className="booking-layout">
      <aside className="booking-aside"><div className="eyebrow" style={{color:"#b8caaf"}}>Your wellness profile</div><h1 className="serif">Let&apos;s prepare<br/>for your healing.</h1><p>Share only what feels comfortable. Your details remain private and are used to personalize the healing session.</p><div className="aside-step"><b>1</b><span>Personal details</span></div><div className="aside-step"><b>2</b><span>Conditions & medications</span></div><div className="aside-step"><b>3</b><span>Preferred time</span></div></aside>
      <form className="booking-form" onSubmit={submit}>
        <div className="form-heading"><div><span className="eyebrow">Selected program</span><h2 className="serif">{packageName}</h2></div><label className="sample-toggle">Protocol<select><option>Free sample healing</option><option>Minimum 7-session protocol</option><option>Monthly continuous care</option></select></label></div>
        <div className="form-section"><h3>Personal details</h3><div className="field-grid">
          <label>Full name<input name="name" required placeholder="Your name"/></label><label>Age<input name="age" type="number" min="1" max="120" placeholder="e.g. 58"/></label>
          <label>Phone / WhatsApp<input name="phone" required type="tel" placeholder="+91 ..."/></label><label>City / Location<input name="location" placeholder="City, country"/></label>
        </div></div>
        <div className="form-section"><h3>How are you feeling?</h3><p className="form-copy">Select all that apply. You can add more in the notes.</p><div className="condition-picks">{conditions.map(c=><button type="button" key={c} className={selected.includes(c)?"selected":""} onClick={()=>setSelected(s=>s.includes(c)?s.filter(x=>x!==c):[...s,c])}>{selected.includes(c)?"✓ ":""}{c}</button>)}</div>
          <div className="voice-row"><button type="button" className={listening?"mic listening":"mic"} onClick={toggleVoice}><Mic size={18}/>{listening?"Listening...":"Speak your details"}</button><span>or type below</span></div>
          <textarea id="notes" name="notes" rows={4} placeholder="Describe symptoms, co-existing conditions or concerns..."/>
        </div>
        <div className="form-section"><h3>Current medications</h3><textarea name="medications" rows={3} placeholder="Speak or type medicines, tablets, insulin or ongoing treatments..."/></div>
        <div className="form-section"><h3>Preferred session time</h3><div className="field-grid"><label>Date<input type="date" required/></label><label>Time zone<select><option>Asia/Kolkata (IST)</option><option>America/New_York (EST)</option><option>Europe/London (GMT)</option><option>Asia/Dubai (GST)</option></select></label></div></div>
        <label className="upload-box"><UploadCloud size={24}/><strong>Upload supporting medical records</strong><span>PDF, JPG or PNG · up to 10 MB</span><input type="file" multiple accept=".pdf,.jpg,.jpeg,.png"/></label>
        <button className="btn btn-primary submit-btn" type="submit">Submit healing setup <CheckCircle2 size={17}/></button>
      </form>
    </div>
  </main>;
}

type SpeechRecognitionResultEvent={results:ArrayLike<ArrayLike<{transcript:string}>>};
type SpeechRecognitionLike={lang:string;onstart:()=>void;onend:()=>void;onresult:(event:SpeechRecognitionResultEvent)=>void;start:()=>void};
