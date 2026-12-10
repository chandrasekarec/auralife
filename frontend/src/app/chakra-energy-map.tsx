"use client";

import type { ApiChakra } from "../lib/api";

const chakraPositions: Record<string, { x: number; y: number }> = {
  crown: { x: 100, y: 28 },
  ajna: { x: 100, y: 61 },
  throat: { x: 100, y: 94 },
  "heart-front": { x: 100, y: 132 },
  "heart-back": { x: 119, y: 137 },
  "solar-plexus": { x: 100, y: 169 },
  navel: { x: 100, y: 198 },
  spleen: { x: 80, y: 194 },
  "meng-mein": { x: 120, y: 198 },
  sex: { x: 100, y: 228 },
  basic: { x: 100, y: 258 },
};

function getChakraPosition(chakra: ApiChakra, index: number) {
  const knownPosition = chakraPositions[chakra.slug];
  if (knownPosition) return knownPosition;
  const order = chakra.sortOrder || index + 1;
  return {
    x: 100,
    y: 28 + ((Math.min(Math.max(order, 1), 11) - 1) / 10) * 230,
  };
}

export default function ChakraEnergyMap({
  chakras,
  selectedIndex = -1,
  compact = false,
  className = "",
  onSelect,
}: {
  chakras: ApiChakra[];
  selectedIndex?: number;
  compact?: boolean;
  className?: string;
  onSelect?: (index: number) => void;
}) {
  return (
    <div className={`chakra-energy-map-wrap${compact ? " chakra-energy-map-wrap--hero" : ""}${className ? ` ${className}` : ""}`}>
      <svg
        className="chakra-energy-map"
        viewBox="0 0 200 290"
        preserveAspectRatio="xMidYMid meet"
        focusable="false"
        aria-hidden="true"
      >
        <path
          className="chakra-central-path"
          d="M100 262C96 237 104 222 100 202S104 174 100 151 104 120 100 96 104 63 100 28"
        />
        <g className="chakra-silhouette">
          <ellipse cx="100" cy="43" rx="15" ry="19" />
          <path d="M92 60v10l-13 6c-7 4-11 12-10 22l6 42c2 12 12 19 25 19s23-7 25-19l6-42c1-10-3-18-10-22l-13-6V60" />
          <path d="M79 78c-8 3-13 10-17 22l-8 25c-2 7 2 12 8 13l14-26m45-34c8 3 13 10 17 22l8 25c2 7-2 12-8 13l-14-26" />
          <path d="M82 156c-12 5-26 12-36 22-8 8-7 15 2 18 15 5 35-6 52-14 17 8 37 19 52 14 9-3 10-10 2-18-10-10-24-17-36-22" />
          <path className="chakra-silhouette-detail" d="M83 133c5 7 11 10 17 10s12-3 17-10" />
        </g>
        <path className="chakra-side-path" d="M100 132C91 148 87 174 80 194m20-62c9 16 13 42 20 66" />
        {chakras.map((chakra, index) => {
          const point = getChakraPosition(chakra, index);
          const selected = index === selectedIndex;
          return (
            <g
              className={`chakra-energy-point${selected ? " is-selected" : ""}`}
              key={chakra.slug}
              style={{ color: chakra.color }}
              transform={`translate(${point.x} ${point.y})`}
              onPointerEnter={() => onSelect?.(index)}
            >
              <circle className="chakra-point-halo" r="9" />
              <circle className="chakra-point-core" r="3.5" />
            </g>
          );
        })}
      </svg>
      <span className="chakra-path-particle" />
    </div>
  );
}
