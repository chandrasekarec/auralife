"use client";

import { useEffect, useRef, useState } from "react";

type EnergyFlowVariant = "ambient" | "chakra" | "distance" | "hero" | "quiet";

export default function EnergyFlow({
  variant = "ambient",
}: {
  variant?: EnergyFlowVariant;
}) {
  const flowRef = useRef<HTMLDivElement>(null);
  const [active, setActive] = useState(false);

  useEffect(() => {
    const flow = flowRef.current;
    const host = flow?.parentElement;
    if (!flow || !host) return;

    let intersects = false;
    const syncActivity = () => {
      const nextActive = intersects && !document.hidden;
      setActive(nextActive);
      host.classList.toggle("energy-flow-active", nextActive);
    };

    const observer = "IntersectionObserver" in window
      ? new IntersectionObserver(([entry]) => {
          intersects = entry.isIntersecting;
          syncActivity();
        }, { rootMargin: "80px", threshold: 0 })
      : null;

    document.addEventListener("visibilitychange", syncActivity);
    if (observer) {
      observer.observe(flow);
    } else {
      intersects = true;
      syncActivity();
    }

    return () => {
      observer?.disconnect();
      document.removeEventListener("visibilitychange", syncActivity);
      host.classList.remove("energy-flow-active");
    };
  }, []);

  useEffect(() => {
    flowRef.current?.classList.toggle("is-active", active);
  }, [active]);

  return (
    <div ref={flowRef} className={`energy-flow energy-flow--${variant}`} aria-hidden="true">
      <svg
        className="energy-flow-pathways"
        viewBox="0 0 640 420"
        preserveAspectRatio="none"
        focusable="false"
      >
        <path d="M-40 300C100 250 120 90 270 130s160 210 410 80" />
        <path d="M-40 100c150 130 220 230 340 190S480 90 680 180" />
        <path d="M60 460c100-180 170-260 290-230s170 90 250-30" />
      </svg>
      {variant === "distance" && (
        <svg className="distance-energy-link" viewBox="0 0 1000 360" preserveAspectRatio="none" focusable="false">
          <path className="distance-energy-trail" d="M155 214C330 100 670 100 845 214" />
          <g className="distance-energy-figure" transform="translate(118 92)">
            <circle cx="38" cy="22" r="13" />
            <path d="M38 38v56m-1-42c-21 0-28 15-31 34m32-34c21 0 28 15 31 34M37 92c-22 8-35 22-31 31 7 10 24 7 40-3 16 10 33 13 40 3 6-9-7-23-31-31" />
          </g>
          <g className="distance-energy-figure" transform="translate(782 92)">
            <circle cx="38" cy="22" r="13" />
            <path d="M38 38v56m-1-42c-21 0-28 15-31 34m32-34c21 0 28 15 31 34M37 92c-22 8-35 22-31 31 7 10 24 7 40-3 16 10 33 13 40 3 6-9-7-23-31-31" />
          </g>
        </svg>
      )}
      <span className="energy-flow-wave energy-flow-wave--one" />
      <span className="energy-flow-wave energy-flow-wave--two" />
      <span className="energy-flow-particle energy-flow-particle--one" />
      <span className="energy-flow-particle energy-flow-particle--two" />
      <span className="energy-flow-particle energy-flow-particle--three" />
    </div>
  );
}
