"use client";

import type { KeyboardEvent } from "react";
import type { ChakraCenter, ChakraCenterId } from "./chakra-visualization-data";

export type ChakraBodyView = "front" | "back";

const viewBox = { width: 640, height: 760 };
const stars = [
  [48, 96, 1.4], [91, 178, 1], [116, 87, 1.2], [151, 221, .8],
  [187, 105, 1.1], [224, 172, .8], [452, 95, 1], [501, 177, 1.3],
  [559, 110, .8], [592, 225, 1.1], [64, 314, .8], [577, 342, 1],
  [77, 472, 1.2], [560, 500, .8], [120, 612, 1], [521, 643, 1.1],
];

function handleNodeKeyDown(event: KeyboardEvent<SVGGElement>, id: ChakraCenterId, onSelect: (id: ChakraCenterId) => void) {
  if (event.key === "Enter" || event.key === " ") {
    event.preventDefault();
    onSelect(id);
  }
}

export default function ChakraVisualization({
  centers,
  selectedId,
  view,
  frontLabel,
  backLabel,
  sceneLabel,
  chakraNamesLabel,
  bodyImageSrc,
  onSelect,
  onViewChange,
}: {
  centers: ChakraCenter[];
  selectedId: ChakraCenterId;
  view: ChakraBodyView;
  frontLabel: string;
  backLabel: string;
  sceneLabel: string;
  chakraNamesLabel: string;
  bodyImageSrc?: string;
  onSelect: (id: ChakraCenterId) => void;
  onViewChange: (view: ChakraBodyView) => void;
}) {
  const bodyImage = bodyImageSrc
    ? { href: bodyImageSrc, x: 40, y: 126, width: 560, height: 315 }
    : { href: "/images/chakra-human-meditation.png", x: 54, y: 61, width: 532, height: 631 };

  return (
    <div className={`chakra-live-visualization chakra-live-visualization--${view}`}>
      <div className="chakra-view-switch" role="group" aria-label={sceneLabel}>
        <button type="button" aria-pressed={view === "front"} onClick={() => onViewChange("front")}>
          {frontLabel}
        </button>
        <button type="button" aria-pressed={view === "back"} onClick={() => onViewChange("back")}>
          {backLabel}
        </button>
      </div>

      <svg
        className="chakra-live-scene"
        viewBox={`0 0 ${viewBox.width} ${viewBox.height}`}
        role="group"
        aria-label={sceneLabel}
        preserveAspectRatio="xMidYMid meet"
      >
        <defs>
          <radialGradient id="chakra-body-aura">
            <stop offset="0%" stopColor="#e9ddff" stopOpacity=".30" />
            <stop offset="54%" stopColor="#9b9ce8" stopOpacity=".16" />
            <stop offset="82%" stopColor="#657bd0" stopOpacity=".07" />
            <stop offset="100%" stopColor="#657bd0" stopOpacity="0" />
          </radialGradient>
          <linearGradient id="chakra-nadi-rainbow" x1="0" x2="0" y1="1" y2="0">
            <stop offset="0%" stopColor="#c99156" />
            <stop offset="13%" stopColor="#f05a62" />
            <stop offset="27%" stopColor="#f39244" />
            <stop offset="39%" stopColor="#efd24d" />
            <stop offset="52%" stopColor="#5bd18b" />
            <stop offset="65%" stopColor="#50c5d5" />
            <stop offset="78%" stopColor="#6b7ef2" />
            <stop offset="89%" stopColor="#b176e2" />
            <stop offset="100%" stopColor="#eee2b8" />
          </linearGradient>
          <linearGradient id="chakra-premium-beam" x1="0" x2="0" y1="1" y2="0">
            <stop offset="0%" stopColor="#f0a56a" stopOpacity=".08" />
            <stop offset="18%" stopColor="#ef5e72" stopOpacity=".16" />
            <stop offset="38%" stopColor="#efbd55" stopOpacity=".19" />
            <stop offset="58%" stopColor="#55d6b1" stopOpacity=".24" />
            <stop offset="78%" stopColor="#7d98ff" stopOpacity=".20" />
            <stop offset="100%" stopColor="#eee2b8" stopOpacity=".06" />
          </linearGradient>
          <radialGradient id="chakra-premium-core">
            <stop offset="0%" stopColor="#ffffff" stopOpacity=".34" />
            <stop offset="18%" stopColor="#bde3ff" stopOpacity=".24" />
            <stop offset="48%" stopColor="#9c93ef" stopOpacity=".12" />
            <stop offset="100%" stopColor="#6d77e8" stopOpacity="0" />
          </radialGradient>
          <filter id="chakra-soft-glow" x="-80%" y="-80%" width="260%" height="260%">
            <feGaussianBlur stdDeviation="3" result="blur" />
            <feMerge>
              <feMergeNode in="blur" />
              <feMergeNode in="SourceGraphic" />
            </feMerge>
          </filter>
        </defs>

        <g className="chakra-starfield" aria-hidden="true">
          {stars.map(([cx, cy, r], index) => (
            <circle key={index} cx={cx} cy={cy} r={r} className={index % 4 === 0 ? "chakra-star chakra-star--bright" : "chakra-star"} />
          ))}
          <ellipse cx="320" cy="382" rx="300" ry="206" fill="url(#chakra-body-aura)" />
          <ellipse className="chakra-premium-aura" cx="320" cy="382" rx="188" ry="292" fill="url(#chakra-premium-core)" />
          <path className="chakra-premium-beam" d="M320 688C298 570 342 478 320 392S342 216 320 34Z" fill="url(#chakra-premium-beam)" />
          <path className="chakra-premium-wing chakra-premium-wing--left" d="M318 662C176 610 76 516 58 386 42 272 126 178 208 118" />
          <path className="chakra-premium-wing chakra-premium-wing--right" d="M322 662C464 610 564 516 582 386 598 272 514 178 432 118" />
          <path className="chakra-nebula chakra-nebula--one" d="M0 266C100 212 150 280 250 242S420 188 640 256" />
          <path className="chakra-nebula chakra-nebula--two" d="M0 535C106 475 182 560 280 520S470 460 640 540" />
        </g>

        <g className="chakra-sacred-geometry" aria-hidden="true">
          <ellipse className="chakra-golden-orbit chakra-golden-orbit--outer" cx="320" cy="380" rx="270" ry="324" />
          <ellipse className="chakra-golden-orbit chakra-golden-orbit--inner" cx="320" cy="380" rx="230" ry="284" />
          <path d="M320 58C445 175 445 585 320 702C195 585 195 175 320 58Z" />
        </g>

        <g className="chakra-body-silhouette" aria-hidden="true">
          <ellipse className="chakra-body-aura" cx="320" cy="405" rx="150" ry="286" />
          <image
            className="chakra-human-figure"
            href={bodyImage.href}
            x={bodyImage.x}
            y={bodyImage.y}
            width={bodyImage.width}
            height={bodyImage.height}
            preserveAspectRatio="xMidYMid meet"
            transform={view === "back" ? "translate(640 0) scale(-1 1)" : undefined}
          />
        </g>

        <g className="chakra-energy-field" aria-hidden="true">
          <path className="chakra-nadi chakra-nadi--sushumna" d="M320 668C306 594 334 530 320 465S334 397 320 360 334 326 320 294 332 257 320 228 332 200 320 174 330 151 320 132 330 111 320 94 328 76 320 58 326 39 320 22" />
          <path className="chakra-nadi chakra-nadi--ida" d="M310 668C366 625 274 574 330 526S274 477 330 430 276 383 328 351 276 319 328 286 277 253 328 222 282 193 326 166 288 139 324 116 296 91 322 66 302 43 320 22" />
          <path className="chakra-nadi chakra-nadi--pingala" d="M330 668C274 625 366 574 310 526S366 477 310 430 364 383 312 351 364 319 312 286 363 253 312 222 358 193 314 166 352 139 316 116 344 91 318 66 338 43 320 22" />
          <path className="chakra-nadi chakra-nadi--current" d="M320 668C306 594 334 530 320 465S334 397 320 360 334 326 320 294 332 257 320 228 332 200 320 174 330 151 320 132 330 111 320 94 328 76 320 58 326 39 320 22" />
          <circle className="chakra-flow-particle chakra-flow-particle--one" cx="320" cy="465" r="2.5" />
          <circle className="chakra-flow-particle chakra-flow-particle--two" cx="320" cy="294" r="2" />
          <circle className="chakra-flow-particle chakra-flow-particle--three" cx="320" cy="132" r="1.8" />
        </g>

        <g className="chakra-label-guides" aria-hidden="true">
          {centers.map((center) => {
            const endX = center.labelSide === "left" ? 112 : 528;
            const bendX = center.labelSide === "left" ? 260 : 380;
            return (
              <path
                key={center.id}
                d={`M320 ${center.y}C${bendX} ${center.y} ${endX + (center.labelSide === "left" ? 36 : -36)} ${center.y} ${endX} ${center.y}`}
                style={{ color: center.color }}
              />
            );
          })}
        </g>

        <g className="chakra-selected-connection" aria-hidden="true">
          {centers.filter((center) => center.id === selectedId).map((center) => (
            <g key={center.id} style={{ color: center.color }}>
              <path className="chakra-selected-connection__path" d={`M320 ${center.y}C${center.labelSide === "left" ? 260 : 380} ${center.y - 8} ${center.labelSide === "left" ? 190 : 450} ${center.y + 8} ${center.labelSide === "left" ? 112 : 528} ${center.y}`} />
              <circle className="chakra-selected-connection__end" cx={center.labelSide === "left" ? 112 : 528} cy={center.y} r="3" />
            </g>
          ))}
        </g>

        <g className="chakra-inside-labels" aria-label={chakraNamesLabel}>
          {centers.map((center) => {
            const selected = center.id === selectedId;
            const labelX = center.labelSide === "left" ? 100 : 540;
            const labelY = center.y + 5;
            return (
              <g key={center.id} style={{ color: center.color }}>
                <text
                  className={`chakra-inside-label chakra-inside-label--${center.labelSide}${selected ? " is-selected" : ""}`}
                  x={labelX}
                  y={labelY}
                  textAnchor={center.labelSide === "left" ? "end" : "start"}
                >
                  {center.name}
                </text>
              </g>
            );
          })}
        </g>

        <g className="chakra-mandala-list">
          {centers.map((center) => {
            const selected = center.id === selectedId;
            return (
              <g
                className={`chakra-mandala chakra-mandala--${center.id}${selected ? " is-selected" : ""}`}
                key={center.id}
                transform={`translate(320 ${center.y})`}
                style={{ color: center.color }}
                role="button"
                tabIndex={0}
                aria-label={`${center.name}, ${center.sanskritName}`}
                aria-pressed={selected}
                onClick={() => onSelect(center.id)}
                onKeyDown={(event) => handleNodeKeyDown(event, center.id, onSelect)}
              >
                <circle className="chakra-mandala__aura" r={selected ? 20 : 16} />
                <circle className="chakra-mandala__orbit chakra-mandala__orbit--outer" r="11" />
                <circle className="chakra-mandala__orbit chakra-mandala__orbit--inner" r="7" />
                {Array.from({ length: center.petals }, (_, petal) => (
                  <path
                    className="chakra-mandala__petal"
                    key={petal}
                    d="M0-5C3-9 3-13 0-16-3-13-3-9 0-5Z"
                    transform={`rotate(${(360 / center.petals) * petal})`}
                  />
                ))}
                <circle className="chakra-mandala__core" r={selected ? 3.8 : 3} />
                <circle className="chakra-mandala__spark" cx="0" cy="-18" r="1.2" />
              </g>
            );
          })}
        </g>
      </svg>
    </div>
  );
}
