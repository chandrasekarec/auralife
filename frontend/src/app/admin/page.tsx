"use client";

import { useState,useSyncExternalStore } from "react";
import { LayoutDashboard,Users,Activity,FileText,Settings,Flower2,Download,CheckCircle2 } from "lucide-react";
import { LanguageSwitcher, useLanguage } from "../language-provider";
import Link from "next/link";

const chakras=["Basic","Sex","Meng Mein","Navel","Spleen","Solar Plexus","Heart (Front)","Heart (Back)","Throat","Ajna","Crown"];

function subscribeToBookings(onChange:()=>void) {
  window.addEventListener("storage",onChange);
  window.addEventListener("auralife-bookings-change",onChange);
  return ()=>{
    window.removeEventListener("storage",onChange);
    window.removeEventListener("auralife-bookings-change",onChange);
  };
}

function getBookingsSnapshot() {
  return localStorage.getItem("auralife-bookings")||"[]";
}

export default function AdminPage(){
  const { t }=useLanguage();
  const bookingsJson=useSyncExternalStore(subscribeToBookings,getBookingsSnapshot,()=>"[]");
  const bookings=JSON.parse(bookingsJson) as Array<Record<string,string>>;
  const [tab,setTab]=useState("Dashboard");
  function generateReport(){window.print();}
  const menuItems=[
    ["Dashboard",LayoutDashboard,t.dashboard],
    ["Clients",Users,t.clients],
    ["Chakra Diagnostics",Activity,t.chakraDiagnostics],
    ["Reports",FileText,t.reports],
    ["Settings",Settings,t.settings],
  ] as const;
  const menuLabel=menuItems.find(([key])=>key===tab)?.[2]||t.dashboard;
  return <main className="admin-shell">
    <aside className="admin-sidebar">
      <div className="admin-brand"><Flower2 size={25}/><span><b>AuraLife</b><br/><small>{t.healerDashboard}</small></span></div>
      <nav className="admin-menu">
        {menuItems.map(([key,Icon,label])=><button key={key} className={tab===key?"active":""} onClick={()=>setTab(key)}><Icon size={17}/> {label}</button>)}
      </nav>
    </aside>
    <section className="admin-main">
      <header className="admin-top"><div><span className="eyebrow">{t.overview}</span><h1 className="serif">{menuLabel}</h1></div><div style={{display:"flex",alignItems:"center",gap:12}}><LanguageSwitcher/><Link className="btn btn-outline" href="/book">{t.newBooking}</Link></div></header>
      <div className="stat-grid">
        <div className="stat"><span>{t.activeClients}</span><strong>{bookings.length+18}</strong></div><div className="stat"><span>{t.sessionsWeek}</span><strong>12</strong></div><div className="stat"><span>{t.pendingReviews}</span><strong>3</strong></div><div className="stat"><span>{t.reportsGenerated}</span><strong>7</strong></div>
      </div>
      <div className="admin-grid">
        <section className="panel"><h3>{t.recentFiles}</h3>
          {(bookings.length?bookings:[{id:"AL-48219",name:"Meera S.",package:t.packageTitles[2],createdAt:"Today"}]).slice(0,6).map((b,i)=><div className="client-row" key={b.id||i}><div><strong>{b.name||"New client"}</strong><div className="quote-meta">{b.package||t.packageTitles[0]} · {b.id}</div></div><span className="badge">{i===0?t.newStatus:t.activeStatus}</span></div>)}
        </section>
        <section className="panel"><h3>{t.appointments}</h3>{["10:00 AM · Meera S.","2:30 PM · Rajesh K.","5:00 PM · Parental care"].map(x=><div className="client-row" key={x}><span>{x}</span><span className="badge">{t.confirmed}</span></div>)}</section>
      </div>
      <section className="panel" style={{marginTop:14}}>
        <h3>{t.chakraRecord}</h3>
        <table className="chakra-table"><thead><tr><th>{t.chakras}</th><th>{t.beforeHealing}</th><th>{t.afterHealing}</th></tr></thead><tbody>{chakras.map((c,index)=><tr key={c}><td><strong>{t.chakraName[index]}</strong></td><td><select defaultValue={t.chakraStates[1]}>{t.chakraStates.map(s=><option key={s}>{s}</option>)}</select></td><td><select defaultValue={t.chakraStates[0]}>{t.chakraStates.map(s=><option key={s}>{s}</option>)}</select></td></tr>)}</tbody></table>
        <div className="report-actions"><button className="btn btn-primary" onClick={generateReport}><CheckCircle2 size={15}/> {t.completeSession}</button><button className="btn btn-outline" onClick={generateReport}><Download size={15}/> {t.generateReport}</button></div>
      </section>
    </section>
  </main>;
}
