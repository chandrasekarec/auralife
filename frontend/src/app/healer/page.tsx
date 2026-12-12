"use client";

import { useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { healerRequest, initializeAuthSession, logout, getAuthenticatedRoles } from "../../lib/api";
import { todayInIndia } from "../../lib/time";

type ScheduleAppointment = {
  appointmentId: string;
  bookingReference: string;
  customerName: string;
  customerPhone: string;
  sessionType: string;
  preferredTimeSlot: string | null;
  healingPurpose: string | null;
  clientPhotoUrl: string | null;
  scheduledStartAt: string;
  scheduledEndAt: string;
  status: string;
};

type HealerSchedule = {
  date: string;
  dailyCompleted: number;
  lifetimeCompleted: number;
  appointments: ScheduleAppointment[];
};

export default function HealerPage() {
  const router = useRouter();
  const [date, setDate] = useState("");
  const [schedule, setSchedule] = useState<HealerSchedule | null>(null);
  const [error, setError] = useState("");

  useEffect(() => {
    void initializeAuthSession().then((authenticated) => {
      if (!authenticated || !getAuthenticatedRoles().includes("HEALER")) {
        router.replace("/login");
      }
    });
    setDate(todayInIndia());
  }, [router]);

  useEffect(() => {
    if (!date) return;
    void healerRequest<HealerSchedule>(`/healer/schedule?date=${date}`)
      .then(setSchedule)
      .catch((cause) => setError(cause instanceof Error ? cause.message : "Schedule could not be loaded."));
  }, [date]);

  async function signOut() {
    await logout();
    router.replace("/login");
  }

  return (
    <main className="demo-login" style={{ alignItems: "stretch", padding: "24px" }}>
      <header className="demo-login-header" style={{ width: "100%", maxWidth: "960px", margin: "0 auto" }}>
        <div><strong className="brand-name">AuraLife Healer Workspace</strong></div>
        <button className="btn btn-secondary" type="button" onClick={() => void signOut()}>Sign out</button>
      </header>
      <section className="demo-login-card" style={{ width: "100%", maxWidth: "960px", margin: "24px auto" }}>
        <h1 className="serif">Daily schedule</h1>
        <label>Date<input type="date" value={date} onChange={(event) => setDate(event.target.value)} /></label>
        {schedule && (
          <div style={{ display: "grid", gridTemplateColumns: "repeat(2, minmax(0, 1fr))", gap: "12px", margin: "16px 0" }}>
            <article><strong>{schedule.dailyCompleted}</strong><span> completed today</span></article>
            <article><strong>{schedule.lifetimeCompleted}</strong><span> lifetime completed</span></article>
          </div>
        )}
        {error && <p className="demo-login-message" role="alert">{error}</p>}
        <div style={{ display: "grid", gap: "12px" }}>
          {schedule?.appointments.map((appointment) => (
            <article key={appointment.appointmentId} style={{ border: "1px solid #ddd", borderRadius: "12px", padding: "16px" }}>
              <strong>{appointment.customerName}</strong>
              <div>{appointment.bookingReference} · {appointment.sessionType}</div>
              <div>{appointment.scheduledStartAt.replace("T", " ").slice(0, 16)} · {appointment.preferredTimeSlot || "—"}</div>
              {appointment.healingPurpose && <p><strong>Purpose:</strong> {appointment.healingPurpose}</p>}
              {appointment.clientPhotoUrl && (
                <img src={appointment.clientPhotoUrl} alt="Client reference" style={{ maxWidth: "240px", maxHeight: "240px", objectFit: "cover" }} />
              )}
            </article>
          ))}
          {schedule?.appointments.length === 0 && <p>No assigned sessions for this date.</p>}
        </div>
      </section>
    </main>
  );
}
