"use client";

import { useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { ClinicalAnalyticsWorkspace } from "../../clinical-analytics-workspace";
import { getAuthenticatedRoles, initializeAuthSession } from "../../../lib/api";

export default function LeadClinicalAnalytics() {
  const router = useRouter();
  const [authorized, setAuthorized] = useState(false);

  useEffect(() => {
    void initializeAuthSession().then((ok) => {
      if (!ok || !getAuthenticatedRoles().includes("LEAD_PRACTITIONER")) {
        router.replace("/login");
        return;
      }
      setAuthorized(true);
    });
  }, [router]);

  return <main className="la-shell">
    <header className="la-header">
      <button type="button" onClick={() => router.push("/lead")}>← Dashboard</button>
      <span>AURALIFE · OPERATIONS</span>
    </header>
    {authorized && <ClinicalAnalyticsWorkspace basePath="/lead" />}
    <style jsx>{`
      .la-shell{max-width:1480px;margin:auto;padding:28px 22px;color:#193a31}
      .la-header{display:flex;align-items:center;gap:14px;margin-bottom:16px}
      .la-header span{font-size:11px;letter-spacing:.14em;color:#438268;font-weight:700}
      button{border:0;background:#eaf2ed;border-radius:8px;padding:9px 12px;cursor:pointer;color:#193a31}
      @media(max-width:720px){.la-shell{padding:18px 12px}}
    `}</style>
  </main>;
}
