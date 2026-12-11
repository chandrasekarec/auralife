"use client";

import { useState } from "react";
import type { CSSProperties } from "react";
import Image from "next/image";
import Link from "next/link";
import { ArrowDown, ArrowRight, Sparkles } from "lucide-react";
import { useLanguage } from "../../language-provider";
import ChakraVisualization, { type ChakraBodyView } from "../../chakra-visualization";
import { getChakraCenters, type ChakraCenterId } from "../../chakra-visualization-data";
import { pranicHealingCopy } from "../../pranic-healing-copy";
import styles from "./pranic-healing.module.css";

const chakraIds: ChakraCenterId[] = [
  "earth-star",
  "root",
  "sacral",
  "solar-plexus",
  "heart",
  "throat",
  "third-eye",
  "crown",
  "soul-star",
  "stellar-gateway",
  "universal",
];

export default function PranicHealingPage() {
  const { language } = useLanguage();
  const copy = pranicHealingCopy[language];
  const centers = getChakraCenters(language);
  const [selectedCenterId, setSelectedCenterId] = useState<ChakraCenterId>("heart");
  const [bodyView, setBodyView] = useState<ChakraBodyView>("front");
  const selectedCenter = centers.find((center) => center.id === selectedCenterId) ?? centers[0];

  return (
    <main className={styles.page}>
      <section className={styles.hero}>
        <div className={styles.heroStars} aria-hidden="true" />
        <div className={`${styles.heroInner} container`}>
          <div className={styles.heroCopy}>
            <p className={styles.eyebrow}><Sparkles size={15} aria-hidden="true" />{copy.heroEyebrow}</p>
            <h1 className="serif">{copy.heroTitle}</h1>
            <p className={styles.heroLead}>{copy.heroCopy}</p>
            <a className="btn btn-primary" href="#introduction">
              {copy.heroLink}<ArrowDown size={16} aria-hidden="true" />
            </a>
          </div>
          <div className={styles.heroPortrait}>
            <div className={styles.heroOrbit} aria-hidden="true" />
            <div className={styles.heroOrbitInner} aria-hidden="true" />
            <Image
              className={styles.heroImage}
              src="/images/chakra-human-meditation.png"
              alt={copy.heroImageAlt}
              fill
              priority
              sizes="(max-width: 760px) 90vw, 46vw"
            />
            <span className={styles.heroAura} aria-hidden="true" />
            <span className={styles.heroCaption}>{copy.auraModelTitle}<i aria-hidden="true" /></span>
          </div>
        </div>
        <div className={styles.heroBottom} aria-hidden="true"><span />{copy.heroFooter}<span /></div>
      </section>

      <section className={`${styles.section} ${styles.introduction}`} id="introduction">
        <div className={`container ${styles.narrowContainer}`}>
          <div className={styles.sectionHeading}>
            <p className={styles.eyebrow}>{copy.overviewEyebrow}</p>
            <h2 className="serif">{copy.overviewTitle}</h2>
            <p>{copy.overviewCopy}</p>
          </div>
          <div className={styles.conceptGrid}>
            <article className={styles.conceptCard}>
              <span className={styles.conceptNumber}>01</span>
              <h3 className="serif">{copy.pranaTitle}</h3>
              <p>{copy.pranaCopy}</p>
            </article>
            <article className={styles.conceptCard}>
              <span className={styles.conceptNumber}>02</span>
              <h3 className="serif">{copy.auraTitle}</h3>
              <p>{copy.auraCopy}</p>
            </article>
          </div>
          <p className={styles.principleNote}>{copy.principlesNote}</p>
        </div>
      </section>

      <section className={`${styles.section} ${styles.energySection}`}>
        <div className="container">
          <div className={styles.sectionHeading}>
            <p className={styles.eyebrow}>{copy.energyEyebrow}</p>
            <h2 className="serif">{copy.energyTitle}</h2>
            <p>{copy.energyCopy}</p>
          </div>
          <div className={styles.energyGrid}>
            <article className={styles.auraCard}>
              <span className={styles.auraOrb} aria-hidden="true" />
              <h3 className="serif">{copy.auraModelTitle}</h3>
              <p>{copy.auraModelCopy}</p>
            </article>
            <article className={styles.channelsCard}>
              <span className={styles.channelGlyph} aria-hidden="true"><i /><i /><i /></span>
              <h3 className="serif">{copy.channelsTitle}</h3>
              <p>{copy.channelsCopy}</p>
              <ul>
                {copy.channels.map((channel) => (
                  <li key={channel.name}><strong>{channel.name}</strong><span>{channel.copy}</span></li>
                ))}
              </ul>
            </article>
          </div>
        </div>
      </section>

      <section className={`${styles.section} ${styles.chakraSection}`} id="chakras">
        <div className="container">
          <div className={styles.sectionHeading}>
            <p className={styles.eyebrow}>{copy.chakraEyebrow}</p>
            <h2 className="serif">{copy.chakraTitle}</h2>
            <p>{copy.chakraCopy}</p>
          </div>
          <div className={styles.chakraExplorer}>
            <div className={styles.chakraScene}>
              <ChakraVisualization
                centers={centers}
                selectedId={selectedCenterId}
                view={bodyView}
                frontLabel={copy.frontLabel}
                backLabel={copy.backLabel}
                sceneLabel={copy.sceneLabel}
                chakraNamesLabel={copy.chakraNamesLabel}
                onSelect={setSelectedCenterId}
                onViewChange={setBodyView}
              />
            </div>
            <div className={styles.chakraDetails}>
              <p className={styles.detailEyebrow}>{copy.selectedLabel}</p>
              <span className={styles.chakraSwatch} style={{ backgroundColor: selectedCenter.color, color: selectedCenter.color }} aria-hidden="true" />
              <h3 className="serif" aria-live="polite">{selectedCenter.name}</h3>
              <p className={styles.sanskrit}>{selectedCenter.sanskritName}</p>
              <dl className={styles.chakraFacts}>
                <div><dt>{copy.locationLabel}</dt><dd>{selectedCenter.location}</dd></div>
                <div><dt>{copy.meaningLabel}</dt><dd>{selectedCenter.symbolicMeaning}</dd></div>
                <div><dt>{copy.reflectionLabel}</dt><dd>{selectedCenter.wellnessReflection}</dd></div>
              </dl>
              <p className={styles.modelNote}>{copy.chakraModelNote}</p>
              <Link className={styles.textLink} href="/chakras">{copy.chakraLink}<ArrowRight size={15} aria-hidden="true" /></Link>
            </div>
          </div>
          <div className={styles.chakraSelector}>
            <h3>{copy.chakraSelectLabel}</h3>
            <div className={styles.chakraOptions}>
              {chakraIds.map((id) => {
                const center = centers.find((item) => item.id === id);
                if (!center) return null;
                return (
                  <button
                    className={`${styles.chakraOption}${selectedCenterId === id ? ` ${styles.chakraOptionSelected}` : ""}`}
                    type="button"
                    key={center.id}
                    aria-pressed={selectedCenterId === id}
                    onClick={() => setSelectedCenterId(center.id)}
                    style={{ "--chakra-color": center.color } as CSSProperties & { "--chakra-color": string }}
                  >
                    <span aria-hidden="true" />
                    {center.name}
                  </button>
                );
              })}
            </div>
          </div>
        </div>
      </section>

      <section className={`${styles.section} ${styles.stagesSection}`}>
        <div className="container">
          <div className={styles.sectionHeading}>
            <p className={styles.eyebrow}>{copy.stagesEyebrow}</p>
            <h2 className="serif">{copy.stagesTitle}</h2>
            <p>{copy.stagesCopy}</p>
          </div>
          <div className={styles.stageGrid}>
            {copy.stages.map((stage, index) => (
              <article className={styles.stageCard} key={stage.title}>
                <span className={styles.stageIndex}>0{index + 1}</span>
                <span className={styles.stageLine} aria-hidden="true" />
                <h3 className="serif">{stage.title}</h3>
                <p>{stage.copy}</p>
              </article>
            ))}
          </div>
        </div>
      </section>

      <section className={styles.intentionsSection}>
        <div className={`container ${styles.intentionsInner}`}>
          <div>
            <p className={styles.eyebrow}>{copy.intentionEyebrow}</p>
            <h2 className="serif">{copy.intentionTitle}</h2>
          </div>
          <ul className={styles.intentionList}>
            {copy.intentions.map((intention) => <li key={intention}><Sparkles size={14} aria-hidden="true" />{intention}</li>)}
          </ul>
        </div>
      </section>

      <section className={`${styles.section} ${styles.sessionSection}`} id="experience">
        <div className="container">
          <div className={styles.sectionHeading}>
            <p className={styles.eyebrow}>{copy.sessionEyebrow}</p>
            <h2 className="serif">{copy.sessionTitle}</h2>
            <p>{copy.sessionCopy}</p>
          </div>
          <div className={styles.sessionTimeline}>
            {copy.sessionSteps.map((step, index) => (
              <article className={styles.sessionStep} key={step.title}>
                <span className={styles.sessionStepNumber}>0{index + 1}</span>
                <div><h3 className="serif">{step.title}</h3><p>{step.copy}</p></div>
              </article>
            ))}
          </div>
        </div>
      </section>

      <section className={`${styles.section} ${styles.comparisonSection}`}>
        <div className="container">
          <div className={styles.sectionHeading}>
            <p className={styles.eyebrow}>{copy.comparisonEyebrow}</p>
            <h2 className="serif">{copy.comparisonTitle}</h2>
            <p>{copy.comparisonCopy}</p>
          </div>
          <div className={styles.tableScroll} role="region" aria-label={copy.comparisonLabel} tabIndex={0}>
            <table className={styles.comparisonTable}>
              <caption className={styles.visuallyHidden}>{copy.comparisonLabel}</caption>
              <thead><tr>{copy.comparisonColumns.map((column) => <th scope="col" key={column}>{column}</th>)}</tr></thead>
              <tbody>
                {copy.comparisons.map(([practice, focus, form]) => (
                  <tr key={practice}><th scope="row">{practice}</th><td>{focus}</td><td>{form}</td></tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      </section>

      <section className={`${styles.section} ${styles.faqSection}`}>
        <div className={styles.narrowContainer}>
          <div className={styles.sectionHeading}>
            <p className={styles.eyebrow}>{copy.faqEyebrow}</p>
            <h2 className="serif">{copy.faqTitle}</h2>
          </div>
          <div className={styles.faqList}>
            {copy.faqs.map((faq) => (
              <details key={faq.question}>
                <summary>{faq.question}<span aria-hidden="true" /></summary>
                <p>{faq.answer}</p>
              </details>
            ))}
          </div>
        </div>
      </section>

      <section className={styles.disclaimerSection}>
        <div className={`container ${styles.disclaimerInner}`}>
          <span className={styles.disclaimerMark} aria-hidden="true">i</span>
          <div>
            <h2 className="serif">{copy.disclaimerTitle}</h2>
            <p>{copy.disclaimerCopy}</p>
            <Link href="/wellness-disclaimer">{copy.disclaimerLink}<ArrowRight size={14} aria-hidden="true" /></Link>
          </div>
        </div>
      </section>

      <section className={styles.finalCta}>
        <div className={styles.ctaGeometry} aria-hidden="true"><span /><span /><span /></div>
        <div className={`container ${styles.finalCtaInner}`}>
          <p className={styles.eyebrow}>{copy.finalEyebrow}</p>
          <h2 className="serif">{copy.finalTitle}</h2>
          <p>{copy.finalCopy}</p>
          <Link className="btn btn-primary" href="/book">{copy.bookingLink}<ArrowRight size={16} aria-hidden="true" /></Link>
        </div>
      </section>
    </main>
  );
}
