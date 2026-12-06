import Link from "next/link";

type LegalPageKind = "privacy" | "terms" | "wellness" | "cancellation";

const pageContent: Record<LegalPageKind, { title: string; intro: string; sections: [string, string][] }> = {
  privacy: {
    title: "Privacy notice",
    intro: "This frontend demonstration has no booking backend and is not intended to collect real client information.",
    sections: [
      ["Information entered in the demo", "Form values are held temporarily in page memory to demonstrate the steps. The app does not submit those values to an AuraLife server or save them in localStorage or sessionStorage. Reloading or leaving the page clears the form."],
      ["Voice entry and files", "Optional speech-to-text depends on the browser's speech recognition implementation and settings; consult your browser provider for its processing details. File selection is a visual demo only: files are not read, uploaded, or stored by this app."],
      ["Real client information", "Do not enter real names, contact details, health details, or other sensitive information. A production service would need an approved privacy notice, secure processing, retention rules, and appropriate consent."],
    ],
  },
  terms: {
    title: "Terms and conditions",
    intro: "Draft placeholder for review. These demonstration terms are not a finalized service agreement.",
    sections: [
      ["Website demonstration", "The booking and admin screens are frontend demonstrations. They do not create or confirm an appointment, payment, or service agreement."],
      ["Service details", "Program availability, eligibility, fees, session arrangements, and operating terms have not been configured. Confirm all details directly with the practice before relying on them."],
      ["Finalization", "Have qualified legal counsel review and replace this draft before publishing real service terms."],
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
      ["Before booking", "The website demo does not create appointments. No cancellation, rescheduling, or refund terms have been set here."],
      ["Confirm directly", "Before arranging any real service, ask the practice to provide its current cancellation, rescheduling, and refund terms in writing."],
      ["Finalization", "Replace this placeholder with the practice's approved policy before accepting real bookings or payments."],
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
