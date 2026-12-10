"use client";

import type { KeyboardEvent } from "react";
import type { ChakraCenter, ChakraCenterId } from "./chakra-visualization-data";

export type ChakraBodyView = "front" | "back";

const viewBox = { width: 640, height: 760 };
const flowerCenters = [
  [320, 377], [320, 255], [426, 316], [426, 438],
  [320, 499], [214, 438], [214, 316], [320, 133],
  [532, 377], [320, 621], [108, 377], [426, 560], [214, 560],
];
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
  onSelect,
  onViewChange,
}: {
  centers: ChakraCenter[];
  selectedId: ChakraCenterId;
  view: ChakraBodyView;
  frontLabel: string;
  backLabel: string;
  sceneLabel: string;
  onSelect: (id: ChakraCenterId) => void;
  onViewChange: (view: ChakraBodyView) => void;
}) {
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
            <stop offset="0%" stopColor="#c6d9ff" stopOpacity=".22" />
            <stop offset="68%" stopColor="#8ca7e8" stopOpacity=".09" />
            <stop offset="100%" stopColor="#8ca7e8" stopOpacity="0" />
          </radialGradient>
          <linearGradient id="chakra-body-glass" x1="0" x2="1" y1="0" y2="1">
            <stop offset="0%" stopColor="#e9f4ff" stopOpacity=".16" />
            <stop offset="48%" stopColor="#bcd3ff" stopOpacity=".05" />
            <stop offset="100%" stopColor="#ebdaff" stopOpacity=".16" />
          </linearGradient>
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
          <circle className="chakra-golden-orbit chakra-golden-orbit--outer" cx="320" cy="379" r="248" />
          <circle className="chakra-golden-orbit chakra-golden-orbit--inner" cx="320" cy="379" r="205" />
          {flowerCenters.map(([cx, cy], index) => (
            <circle key={index} cx={cx} cy={cy} r="122" />
          ))}
        </g>

        <g className="chakra-energy-field" aria-hidden="true">
          <path className="chakra-nadi chakra-nadi--sushumna" d="M320 661C312 603 329 575 320 535S329 485 320 473 329 430 320 411 329 370 320 349 329 309 320 286 329 254 320 235 326 215 320 198 324 169 320 151 324 123 320 103 323 78 320 54" />
          <path className="chakra-nadi chakra-nadi--ida" d="M308 641C365 601 274 566 332 526S275 480 326 439 275 389 326 349 274 307 326 267 278 215 324 177 287 112 320 54" />
          <path className="chakra-nadi chakra-nadi--pingala" d="M332 641C275 601 366 566 308 526S365 480 314 439 365 389 314 349 366 307 314 267 362 215 316 177 353 112 320 54" />
          <path className="chakra-nadi chakra-nadi--current" d="M320 661C312 603 329 575 320 535S329 485 320 473 329 430 320 411 329 370 320 349 329 309 320 286 329 254 320 235 326 215 320 198 324 169 320 151 324 123 320 103 323 78 320 54" />
          <circle className="chakra-flow-particle chakra-flow-particle--one" cx="320" cy="611" r="3" />
          <circle className="chakra-flow-particle chakra-flow-particle--two" cx="320" cy="455" r="2.3" />
          <circle className="chakra-flow-particle chakra-flow-particle--three" cx="320" cy="314" r="2" />
        </g>

        <g className="chakra-body-silhouette" aria-hidden="true">
          <path className="chakra-body-aura" d="M320 159C388 159 436 212 451 284 475 392 471 492 528 539 578 580 514 616 440 605 390 598 356 577 320 556 284 577 250 598 200 605 126 616 62 580 112 539 169 492 165 392 189 284 204 212 252 159 320 159Z" />
          <ellipse className="chakra-body-head" cx="320" cy="205" rx="35" ry="44" />
          <path className="chakra-body-neck" d="M300 239v29m40-29v29" />
          <path className="chakra-body-torso" d="M300 252C285 263 261 267 244 279 218 297 214 328 224 361l22 70c9 28 36 42 74 47 38-5 65-19 74-47l22-70c10-33 6-64-20-82-17-12-41-16-56-27" />
          <path className="chakra-body-lotus" d="M282 456c-37 10-78 30-111 54-27 20-20 47 13 51 39 5 88-19 136-44 48 25 97 49 136 44 33-4 40-31 13-51-33-24-74-44-111-54-12 16-24 27-38 34-14-7-26-18-38-34Z" />
          <path className="chakra-body-arm" d="M255 279c-37 8-59 32-71 66l-18 51c-7 20 1 36 19 47 18 11 28 23 34 40m166-204c37 8 59 32 71 66l18 51c7 20-1 36-19 47-18 11-28 23-34 40" />
          <path className="chakra-body-hand" d="M203 479c5-10 15-12 23-5 7 6 7 15 1 20-6 5-15 2-18-4-3-7 1-13 8-14m220 3c-5-10-15-12-23-5-7 6-7 15-1 20 6 5 15 2 18-4 3-7-1-13-8-14" />
          <path className="chakra-body-front-detail" d="M282 290c12 13 25 19 38 19s26-6 38-19M285 353c11 9 23 13 35 13s24-4 35-13" />
          <g className="chakra-body-back-detail">
            <path d="M320 269v190m-48-132c17 18 32 27 48 27s31-9 48-27m-67 70c-10 12-18 24-22 39m82-39c10 12 18 24 22 39" />
            <circle cx="320" cy="315" r="2.5" /><circle cx="320" cy="344" r="2.5" />
            <circle cx="320" cy="373" r="2.5" /><circle cx="320" cy="402" r="2.5" />
          </g>
        </g>

        <g className="chakra-label-guides" aria-hidden="true">
          {centers.map((center) => {
            const endX = center.labelSide === "left" ? 208 : 432;
            const bendX = center.labelSide === "left" ? 270 : 370;
            return (
              <path
                key={center.id}
                d={`M320 ${center.y}C${bendX} ${center.y} ${endX + (center.labelSide === "left" ? 22 : -22)} ${center.y} ${endX} ${center.y}`}
                style={{ color: center.color }}
              />
            );
          })}
        </g>

        <g className="chakra-selected-connection" aria-hidden="true">
          {centers.filter((center) => center.id === selectedId).map((center) => (
            <g key={center.id} style={{ color: center.color }}>
              <path className="chakra-selected-connection__path" d={`M320 ${center.y}C395 ${center.y - 10} 475 ${center.y + 10} 604 ${center.y}`} />
              <circle className="chakra-selected-connection__end" cx="604" cy={center.y} r="4" />
            </g>
          ))}
        </g>

        <g className="chakra-inside-labels" aria-label="Chakra names">
          {centers.filter((center) => center.id !== "heart").map((center) => {
            const selected = center.id === selectedId;
            const labelX = center.labelSide === "left" ? 208 : 432;
            return (
              <text
                className={`chakra-inside-label chakra-inside-label--${center.labelSide}${selected ? " is-selected" : ""}`}
                key={center.id}
                x={labelX}
                y={center.y + 4}
                textAnchor={center.labelSide === "left" ? "end" : "start"}
                style={{ color: center.color }}
              >
                {center.name}
              </text>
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
                <circle className="chakra-mandala__aura" r={selected ? 28 : 23} />
                <circle className="chakra-mandala__orbit chakra-mandala__orbit--outer" r="21" />
                <circle className="chakra-mandala__orbit chakra-mandala__orbit--inner" r="13" />
                {Array.from({ length: center.petals }, (_, petal) => (
                  <path
                    className="chakra-mandala__petal"
                    key={petal}
                    d="M0-9C5-17 5-25 0-30-5-25-5-17 0-9Z"
                    transform={`rotate(${(360 / center.petals) * petal})`}
                  />
                ))}
                <circle className="chakra-mandala__core" r={selected ? 5 : 3.6} />
                <circle className="chakra-mandala__spark" cx="0" cy="-34" r="1.7" />
              </g>
            );
          })}
        </g>
      </svg>
    </div>
  );
}
