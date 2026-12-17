"use client";

import { useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { getAuthenticatedRoles, initializeAuthSession } from "../../lib/api";
import { SignatureWorkspace } from "../signature-workspace";

type Role = "CUSTOMER" | "HEALER" | "LEAD_PRACTITIONER" | "ADMIN";

export default function SignaturesPage() {
  const router = useRouter();
  const [role, setRole] = useState<Role | null>(null);

  useEffect(() => {
    let active = true;
    void initializeAuthSession().then((authenticated) => {
      if (!active) return;
      if (!authenticated) {
        router.replace("/login");
        return;
      }
      const roles = getAuthenticatedRoles();
      const selected = (["ADMIN", "LEAD_PRACTITIONER", "HEALER", "CUSTOMER"] as Role[])
        .find((item) => roles.includes(item));
      if (!selected) {
        router.replace("/login");
        return;
      }
      setRole(selected);
    });
    return () => { active = false; };
  }, [router]);

  if (!role) return <main style={{ padding: 40 }}>Loading secure signature workspace…</main>;
  return <SignatureWorkspace role={role} />;
}
