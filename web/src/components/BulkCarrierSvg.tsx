import { fmtComma, fmtTrim } from "@/engine/format";
import type { HoldItem } from "@/engine/types";

interface BulkCarrierSvgProps {
  holds: HoldItem[];
  selectedIndices?: number[];
  pouredMap?: Record<number, number>;
  trimM?: number;
  maxSelection?: number;
  onToggleHold?: (idx: number) => void;
  subtitle?: string;
}

export function BulkCarrierSvg({
  holds,
  selectedIndices = [],
  pouredMap = {},
  trimM = 0,
  onToggleHold,
  subtitle,
}: BulkCarrierSvgProps) {
  const n = holds.length;
  const selSet = new Set(selectedIndices);
  const maxW = Math.max(
    1,
    ...Object.values(pouredMap).map((v) => (Number.isFinite(v) ? Math.abs(v) : 0))
  );
  // Subtle visual tilt proportional to trim (+ = by stern -> left side lower)
  const clampedTrim = Math.max(-2.5, Math.min(2.5, Number.isFinite(trimM) ? trimM : 0));
  const rotDeg = -clampedTrim * 0.9;

  const holdStartX = 128;
  const holdSpanW = 472;
  const gap = 5;
  const holdW = (holdSpanW - gap * (n - 1)) / n;

  return (
    <div className="maritime-hull-bg relative overflow-hidden rounded-2xl border border-[var(--border)] p-3">
      <div className="mb-1.5 flex items-center justify-between gap-2 text-xs">
        <span className="font-bold tracking-wide text-slate-800 dark:text-sky-100">
          BULK CARRIER PROFILE ({n} HOLDS)
        </span>
        <span className="font-mono-num rounded-full bg-slate-900/12 px-2.5 py-0.5 text-[11px] font-bold text-slate-800 dark:bg-white/12 dark:text-sky-100">
          {subtitle || `Trim: ${fmtTrim(trimM)}`}
        </span>
      </div>

      <svg
        viewBox="0 0 720 185"
        className="w-full h-auto select-none"
        role="img"
        aria-label={`${n}-hold bulk carrier side profile`}
      >
        {/* Horizon / Waterline */}
        <line
          x1="12"
          y1="138"
          x2="708"
          y2="138"
          stroke="#0284c7"
          strokeWidth="1.6"
          strokeDasharray="6 4"
          opacity="0.7"
        />

        <g transform={`rotate(${rotDeg.toFixed(2)} 360 120)`}>
          {/* Accommodation Block (Aft / Left) */}
          <path
            d="M46 96 L46 58 L82 58 L82 40 L106 40 L106 58 L114 58 L114 96 Z"
            fill="#f8fafc"
            stroke="#475569"
            strokeWidth="1.6"
          />
          {/* Bridge windows */}
          <rect x="86" y="46" width="16" height="5" rx="1.5" fill="#0ea5e9" />
          {/* Funnel */}
          <path d="M56 58 L61 32 L74 32 L76 58 Z" fill="#0f4c75" stroke="#1e293b" strokeWidth="1.4" />
          <rect x="60" y="37" width="14" height="5" fill="#f59e0b" />

          {/* Main Hull */}
          <path
            d="M32 96 L645 96 L678 88 L692 94 L668 150 L54 150 L32 126 Z"
            fill="#1e3a5f"
            stroke="#0f172a"
            strokeWidth="1.8"
          />
          {/* Boot-top / red antifouling band */}
          <path
            d="M44 138 L673 138 L668 150 L54 150 Z"
            fill="#b91c1c"
            opacity="0.88"
          />

          {/* Cargo Holds (Aft = highest hold # on left, Fwd = CH1 on right) */}
          {Array.from({ length: n }, (_, pos) => {
            const idx = n - 1 - pos;
            const hold = holds[idx];
            const x = holdStartX + pos * (holdW + gap);
            const isSel = selSet.has(idx);
            const wMt = pouredMap[idx] || 0;
            const hasLoad = Number.isFinite(wMt) && wMt > 0.5;
            const fillRatio = hasLoad ? Math.max(0.18, Math.min(1, wMt / maxW)) : 0;
            const fillH = Math.round(fillRatio * 34);

            return (
              <g
                key={hold.id}
                onClick={() => onToggleHold?.(idx)}
                className={onToggleHold ? "cursor-pointer" : undefined}
              >
                {/* Hatch coaming */}
                <rect
                  x={x + 2}
                  y={90}
                  width={holdW - 4}
                  height={6}
                  rx={1.5}
                  fill={isSel ? "#f59e0b" : "#94a3b8"}
                />
                {/* Hold box */}
                <rect
                  x={x}
                  y={99}
                  width={holdW}
                  height={37}
                  rx={4}
                  fill={isSel ? "#0c4a6e" : "#172554"}
                  stroke={isSel ? "#fbbf24" : "#64748b"}
                  strokeWidth={isSel ? 2.2 : 1.1}
                />
                {/* Cargo pile fill */}
                {hasLoad && (
                  <rect
                    x={x + 2}
                    y={134 - fillH}
                    width={holdW - 4}
                    height={fillH}
                    rx={2.5}
                    fill="#f59e0b"
                    opacity="0.85"
                  />
                )}
                {/* Hold Label */}
                <text
                  x={x + holdW / 2}
                  y={114}
                  textAnchor="middle"
                  fontSize="10.5"
                  fontWeight="800"
                  fill="#ffffff"
                >
                  {hold.name}
                </text>
                {hasLoad && (
                  <text
                    x={x + holdW / 2}
                    y={129}
                    textAnchor="middle"
                    fontSize="8.5"
                    fontWeight="700"
                    fill="#fef3c7"
                  >
                    {fmtComma(wMt, 0)}t
                  </text>
                )}
              </g>
            );
          })}

          {/* AFT / MID / FWD Labels */}
          <text x="58" y="168" fontSize="10" fontWeight="700" fill="#475569">
            AFT (AP)
          </text>
          <text x="360" y="168" textAnchor="middle" fontSize="10" fontWeight="700" fill="#475569">
            MIDSHIP (⊗)
          </text>
          <text x="665" y="168" textAnchor="end" fontSize="10" fontWeight="700" fill="#475569">
            FWD (FP)
          </text>
        </g>
      </svg>
    </div>
  );
}
