"use client";

import { useState } from "react";
import Image from "next/image";
import Link from "next/link";
import { ArrowDown, ArrowRight, Sparkles } from "lucide-react";
import { useLanguage } from "../../language-provider";
import ChakraVisualization, { type ChakraBodyView } from "../../chakra-visualization";
import { getChakraCenters } from "../../chakra-visualization-data";
import { twinHeartsCopy } from "../../twin-hearts-copy";
import styles from "./meditation-on-twin-hearts.module.css";

type TwinCenterId = "heart" | "crown";

export default function MeditationOnTwinHeartsPage() {
  const { language } = useLanguage();
  const copy = twinHeartsCopy[language];
  const centers = getChakraCenters(language).filter((center) => center.id === "heart" || center.id === "crown");
  const [selectedCenterId, setSelectedCenterId] = useState<TwinCenterId>("heart");
  const [bodyView, setBodyView] = useState<ChakraBodyView>("front");
  const selectedCenter = centers.find((center) => center.id === selectedCenterId) ?? centers[0];

  function selectCenter(id: string) {
    if (id === "heart" || id === "crown") setSelectedCenterId(id);
  }

  return (
    <main className={styles.page}>
      <section className={styles.hero}>
        <div className={styles.heroSky} aria-hidden="true" />
        <div className={`${styles.heroInner} container`}>
          <div className={styles.heroCopy}>
            <p className={styles.eyebrow}><Sparkles size={15} aria-hidden="true" />{copy.heroEyebrow}</p>
            <h1 className="serif">{copy.heroTitle}</h1>
            <p className={styles.heroLead}>{copy.heroCopy}</p>
            <a className="btn btn-primary" href="#introduction">
              {copy.heroAction}<ArrowDown size={16} aria-hidden="true" />
            </a>
          </div>
          <figure className={styles.heroFigure}>
            <Image
              className={styles.heroImage}
              src="/images/twin-hearts-hero.avif"
              alt={copy.heroImageAlt}
              fill
              priority
              sizes="(max-width: 760px) 100vw, 52vw"
            />
            <span className={styles.heroImageGlow} aria-hidden="true" />
          </figure>
        </div>
        <div className={styles.heroFootnote}>{copy.heroFootnote}</div>
      </section>

      <section className={`${styles.section} ${styles.introduction}`} id="introduction">
        <div className={`${styles.narrowContainer} container`}>
          <div className={styles.sectionHeading}>
            <p className={styles.eyebrow}>{copy.introductionEyebrow}</p>
            <h2 className="serif">{copy.introductionTitle}</h2>
            <p>{copy.introductionCopy}</p>
          </div>
          <p className={styles.traditionNote}>{copy.traditionNote}</p>
        </div>
      </section>

      <section className={`${styles.section} ${styles.energySection}`}>
        <div className="container">
          <div className={styles.sectionHeading}>
            <p className={styles.eyebrow}>{copy.energyEyebrow}</p>
            <h2 className="serif">{copy.energyTitle}</h2>
          </div>
          <div className={styles.energyFeature}>
            <figure className={styles.energyFigure}>
              <Image
                src="/images/twin-hearts-energy-centers.avif"
                alt={copy.energyImageAlt}
                fill
                sizes="(max-width: 760px) 100vw, 50vw"
              />
              <figcaption>{copy.energyImageCaption}</figcaption>
            </figure>
            <div className={styles.energyCopy}>
              <span className={styles.energyMark} aria-hidden="true"><i /><i /></span>
              <p>{copy.energyCopy}</p>
            </div>
          </div>
        </div>
      </section>

      <section className={`${styles.section} ${styles.centersSection}`}>
        <div className="container">
          <div className={styles.sectionHeading}>
            <p className={styles.eyebrow}>{copy.chakrasEyebrow}</p>
            <h2 className="serif">{copy.chakrasTitle}</h2>
            <p>{copy.chakrasCopy}</p>
          </div>
          <div className={styles.centerExplorer}>
            <div className={styles.chakraScene}>
              <ChakraVisualization
                centers={centers}
                selectedId={selectedCenterId}
                view={bodyView}
                bodyImageSrc="/images/twin-hearts-visualization.avif"
                frontLabel={copy.frontLabel}
                backLabel={copy.backLabel}
                sceneLabel={copy.chakraSceneLabel}
                chakraNamesLabel={copy.chakraNamesLabel}
                onSelect={selectCenter}
                onViewChange={setBodyView}
              />
            </div>
            <article className={styles.centerDetails} aria-live="polite">
              <p className={styles.centerKicker}>{copy.selectedCenterLabel}</p>
              <span className={styles.centerGlow} style={{ backgroundColor: selectedCenter.color, color: selectedCenter.color }} aria-hidden="true" />
              <h3 className="serif">{selectedCenter.name}{copy.selectedCenterTitleSuffix}</h3>
              <p className={styles.sanskrit}>{selectedCenter.sanskritName}</p>
              <dl>
                <div><dt>{copy.chakraLocationLabel}</dt><dd>{selectedCenter.location}</dd></div>
                <div><dt>{copy.chakraMeaningLabel}</dt><dd>{selectedCenter.symbolicMeaning}</dd></div>
                <div><dt>{copy.chakraReflectionLabel}</dt><dd>{selectedCenter.wellnessReflection}</dd></div>
              </dl>
              <p className={styles.modelNote}>{copy.chakraModelNote}</p>
            </article>
          </div>
          <p className={styles.chakraLinkWrap}>
            <Link href="/chakras">{copy.chakraLink}<ArrowRight size={15} aria-hidden="true" /></Link>
          </p>
        </div>
      </section>

      <section className={`${styles.section} ${styles.preparationSection}`}>
        <div className={`container ${styles.preparationGrid}`}>
          <figure className={styles.preparationFigure}>
            <Image
              src="/images/twin-hearts-preparation.avif"
              alt={copy.preparationImageAlt}
              fill
              sizes="(max-width: 760px) 100vw, 48vw"
            />
          </figure>
          <div className={styles.preparationCopy}>
            <p className={styles.eyebrow}>{copy.preparationEyebrow}</p>
            <h2 className="serif">{copy.preparationTitle}</h2>
            <p>{copy.preparationCopy}</p>
            <ul>
              {copy.preparationTips.map((tip) => <li key={tip}><span aria-hidden="true" />{tip}</li>)}
            </ul>
          </div>
        </div>
      </section>

      <section className={`${styles.section} ${styles.practiceSection}`} id="practice">
        <div className="container">
          <div className={styles.sectionHeading}>
            <p className={styles.eyebrow}>{copy.practiceEyebrow}</p>
            <h2 className="serif">{copy.practiceTitle}</h2>
            <p>{copy.practiceCopy}</p>
          </div>
          <div className={styles.stepList}>
            {copy.steps.map((step, index) => (
              <article className={styles.step} key={step.title}>
                <span className={styles.stepNumber}>0{index + 1}</span>
                <span className={styles.stepConnector} aria-hidden="true" />
                <div><h3 className="serif">{step.title}</h3><p>{step.copy}</p></div>
              </article>
            ))}
          </div>
        </div>
      </section>

      <section className={styles.earthSection}>
        <div className={`container ${styles.earthGrid}`}>
          <div className={styles.earthCopy}>
            <p className={styles.eyebrow}>{copy.earthEyebrow}</p>
            <h2 className="serif">{copy.earthTitle}</h2>
            <p>{copy.earthCopy}</p>
          </div>
          <figure className={styles.earthFigure}>
            <Image
              src="/images/twin-hearts-earth-blessing.avif"
              alt={copy.earthImageAlt}
              fill
              sizes="(max-width: 760px) 100vw, 58vw"
            />
          </figure>
        </div>
      </section>

      <section className={`${styles.section} ${styles.closingPractice}`}>
        <div className={`container ${styles.closingGrid}`}>
          <article>
            <span className={styles.closingNumber}>01</span>
            <h2 className="serif">{copy.groundingTitle}</h2>
            <p>{copy.groundingCopy}</p>
          </article>
          <article>
            <span className={styles.closingNumber}>02</span>
            <h2 className="serif">{copy.thanksgivingTitle}</h2>
            <p>{copy.thanksgivingCopy}</p>
          </article>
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

      <section className={styles.closingSection}>
        <div className={styles.closingGeometry} aria-hidden="true"><span /><span /><span /></div>
        <div className={`container ${styles.closingContent}`}>
          <p className={styles.eyebrow}><Sparkles size={14} aria-hidden="true" />{copy.closingTitle}</p>
          <p>{copy.closingCopy}</p>
          <Link className={styles.closingLink} href="/chakras">{copy.chakraLink}<ArrowRight size={15} aria-hidden="true" /></Link>
        </div>
      </section>
    </main>
  );
}
