import Link from "next/link";

type LegalPageKind = "privacy" | "terms" | "wellness" | "cancellation";

const pageContent: Record<LegalPageKind, { title: string; intro: string; sections: [string, string][] }> = {
  privacy: {
    title: "Privacy notice",
    intro: "AuraLife uses the information you provide to review appointment requests and respond to questions. Please share only what is needed to arrange and manage a session.",
    sections: [
      ["Appointment requests", "The practice stores your name, phone number, optional email and location, selected program, preferred time in India Standard Time (IST), and your recorded privacy and wellness consent versions. A request remains pending until an administrator reviews and schedules it."],
      ["Contact messages", "Your name, optional email address and message are stored so the practice can review them. Do not send medical history, medical records, or sensitive health information."],
      ["Security and retention", "Access to practice records is restricted to authorized staff. Personal information is retained only as reasonably needed to manage requests, appointments, and legal responsibilities."],
    ],
  },
  terms: {
    title: "Terms and conditions",
    intro: "These terms explain the general conditions for using AuraLife’s website and requesting a complementary wellness session.",
    sections: [
      ["Appointment requests", "The practice confirms your appointment after approving and scheduling your request."],
      ["Service details", "Availability, fees, session arrangements, cancellation rules, and operating terms must be confirmed with the practice."],
      ["Website use", "Use this website responsibly and provide accurate contact details. AuraLife may update these terms to reflect changes to the practice or applicable requirements."],
    ],
  },
  wellness: {
    title: "Wellness disclaimer",
    intro: "AuraLife provides complementary wellness support through Pranic Healing and holistic practices.",
    sections: [
      ["Not medical care", "Energy healing does not provide medical diagnosis, treatment, or advice and is not a substitute for care from a qualified healthcare professional."],
      ["Seek professional advice", "For health concerns, diagnosis, treatment decisions, urgent symptoms, or changes to medication, consult an appropriately qualified healthcare professional."],
      ["Individual experiences", "Experiences vary. No specific health, emotional, financial, or other outcome is promised or guaranteed."],
    ],
  },
  cancellation: {
    title: "Cancellation policy",
    intro: "Please contact the practice as soon as possible if you need to cancel or reschedule an appointment.",
    sections: [
      ["Pending requests", "Contact the practice if you need to withdraw a request."],
      ["Confirmed appointments", "Contact the practice directly to request a cancellation or reschedule. Any applicable fee or rescheduling terms will be explained before the appointment is confirmed."],
    ],
  },
};

export default function LegalPage({ kind }: { kind: LegalPageKind }) {
  const content = pageContent[kind];
  return (
    <main className="legal-page">
      <div className="container">
        <Link href="/" className="legal-back-link">← AuraLife</Link>
        <span className="eyebrow">AuraLife · Information</span>
        <h1 className="serif">{content.title}</h1>
        <p className="legal-intro">{content.intro}</p>
        <div className="legal-content">
          {content.sections.map(([heading, copy]) => <section key={heading}><h2>{heading}</h2><p>{copy}</p></section>)}
        </div>
      </div>
    </main>
  );
}
