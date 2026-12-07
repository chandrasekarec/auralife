import Link from "next/link";

type LegalPageKind = "privacy" | "terms" | "wellness" | "cancellation";

const pageContent: Record<LegalPageKind, { title: string; intro: string; sections: [string, string][] }> = {
  privacy: {
    title: "Privacy notice",
    intro: "Appointment requests and contact messages are sent to AuraLife's configured backend and stored for the practice to review. Publish an approved privacy notice and retention schedule before production use.",
    sections: [
      ["Appointment requests", "The practice stores your name, phone number, optional email and location, selected program, preferred time and timezone, and your recorded privacy and wellness consent versions. A request remains pending until an administrator reviews and schedules it."],
      ["Contact messages", "Your name, optional email address and message are stored so the practice can review them. Do not send medical history, medical records, or sensitive health information."],
      ["Security and retention", "Administrator access is protected by authentication and role checks. Configure and publish the approved privacy policy, data-retention period, and applicable contact details before accepting production traffic."],
    ],
  },
  terms: {
    title: "Terms and conditions",
    intro: "Draft placeholder for review. These terms are not a finalized service agreement.",
    sections: [
      ["Appointment requests", "The practice confirms your appointment after approving and scheduling your request."],
      ["Service details", "Availability, fees, session arrangements, cancellation rules, and operating terms must be confirmed with the practice."],
      ["Finalization", "Have qualified legal counsel review and replace this draft before publishing final service terms."],
    ],
  },
  wellness: {
    title: "Wellness disclaimer",
    intro: "AuraLife energy therapy is complementary wellness support only.",
    sections: [
      ["Not medical care", "Energy healing does not provide medical diagnosis, treatment, or advice and is not a substitute for care from a qualified healthcare professional."],
      ["Seek professional advice", "For health concerns, diagnosis, treatment decisions, urgent symptoms, or changes to medication, consult an appropriately qualified healthcare professional."],
      ["Individual experiences", "Experiences vary. No specific health, emotional, financial, or other outcome is promised or guaranteed."],
    ],
  },
  cancellation: {
    title: "Cancellation policy",
    intro: "Policy details are not configured. This page is a placeholder, not a published cancellation agreement.",
    sections: [
      ["Pending requests", "Contact the practice if you need to withdraw a request."],
      ["Confirmed appointments", "Contact the practice directly to request a cancellation or reschedule. No refund terms have been published on this website."],
      ["Finalization", "Replace this placeholder with the practice's approved policy before confirming appointments or accepting payments."],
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
