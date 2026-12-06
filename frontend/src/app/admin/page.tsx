"use client";

import { useEffect,useState } from "react";
import { LayoutDashboard,Users,Activity,FileText,Settings,Flower2,Download,CheckCircle2 } from "lucide-react";

const chakras=["Basic","Sex","Meng Mein","Navel","Spleen","Solar Plexus","Heart (Front)","Heart (Back)","Throat","Ajna","Crown"];
const states=["Balanced / Normal","Congestion","Depletion","Over-Activation","Under-Activation"];

export default function AdminPage(){
  const [bookings,setBookings]=useState<Array<Record<string,string>>>([]);
  const [tab,setTab]=useState("Dashboard");
  useEffect(()=>{setBookings(JSON.parse(localStorage.getItem("auralife-bookings")||"[]"));},[]);
  function generateReport(){window.print();}
  return <main className="admin-shell">
    <aside className="admin-sidebar">
      <div className="admin-brand"><Flower2 size={25}/><span><b>AuraLife</b><br/><small>Healer Console</small></span></div>
      <nav className="admin-menu">
        {[[LayoutDashboard,"Dashboard"],[Users,"Clients"],[Activity,"Chakra Diagnostics"],[FileText,"Reports"],[Settings,"Settings"]].map(([Icon,label])=>{const I=Icon as typeof LayoutDashboard;return <button key={String(label)} className={tab===label?"active":""} onClick={()=>setTab(String(label))}><I size={17}/> {String(label)}</button>;})}
      </nav>
    </aside>
    <section className="admin-main">
      <header className="admin-top"><div><span className="eyebrow">Practice overview</span><h1 className="serif">{tab}</h1></div><a className="btn btn-outline" href="/book">+ New booking</a></header>
      <div className="stat-grid">
        <div className="stat"><span>Active clients</span><strong>{bookings.length+18}</strong></div><div className="stat"><span>Sessions this week</span><strong>12</strong></div><div className="stat"><span>Pending reviews</span><strong>3</strong></div><div className="stat"><span>Reports generated</span><strong>7</strong></div>
      </div>
      <div className="admin-grid">
        <section className="panel"><h3>Recent client files</h3>
          {(bookings.length?bookings:[{id:"AL-48219",name:"Meera S.",package:"Knee joint pain",createdAt:"Today"}]).slice(0,6).map((b,i)=><div className="client-row" key={b.id||i}><div><strong>{b.name||"New client"}</strong><div className="quote-meta">{b.package||"Healing package"} · {b.id}</div></div><span className="badge">{i===0?"New":"Active"}</span></div>)}
        </section>
        <section className="panel"><h3>Today&apos;s appointments</h3>{["10:00 AM · Meera S.","2:30 PM · Rajesh K.","5:00 PM · Parental care"].map(x=><div className="client-row" key={x}><span>{x}</span><span className="badge">Confirmed</span></div>)}</section>
      </div>
      <section className="panel" style={{marginTop:14}}>
        <h3>11-Chakra diagnostic · Session record</h3>
        <table className="chakra-table"><thead><tr><th>Chakra</th><th>Before healing</th><th>After healing</th></tr></thead><tbody>{chakras.map(c=><tr key={c}><td><strong>{c}</strong></td><td><select defaultValue="Congestion">{states.map(s=><option key={s}>{s}</option>)}</select></td><td><select defaultValue="Balanced / Normal">{states.map(s=><option key={s}>{s}</option>)}</select></td></tr>)}</tbody></table>
        <div className="report-actions"><button className="btn btn-primary" onClick={generateReport}><CheckCircle2 size={15}/> Complete session</button><button className="btn btn-outline" onClick={generateReport}><Download size={15}/> Generate report</button></div>
      </section>
    </section>
  </main>;
}
