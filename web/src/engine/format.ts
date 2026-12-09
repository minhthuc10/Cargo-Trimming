import type { SurveyStageInput, TrimDir } from "./types";

export function num(v: unknown): number {
  if (v === null || v === undefined) return NaN;
  const s = String(v).trim().replace(",", ".");
  if (!s) return NaN;
  const n = Number(s);
  return Number.isFinite(n) ? n : NaN;
}

export function optNum(v: unknown): number {
  const s = String(v ?? "").trim();
  if (!s) return 0;
  return num(s);
}

export function fmt(v: number | undefined | null, d = 2): string {
  if (v === undefined || v === null || !Number.isFinite(v)) return "—";
  return v.toFixed(d);
}

export function fmtComma(v: number | undefined | null, d = 1): string {
  if (v === undefined || v === null || !Number.isFinite(v)) return "—";
  return v.toLocaleString("en-US", {
    minimumFractionDigits: d,
    maximumFractionDigits: d,
  });
}

export function fmtSigned(v: number | undefined | null, d = 2): string {
  if (v === undefined || v === null || !Number.isFinite(v)) return "—";
  const rounded = Math.abs(v) < 0.5 * Math.pow(10, -d) ? 0 : v;
  return (rounded > 0 ? "+" : "") + rounded.toFixed(d);
}

export function fmtTrim(t: number | undefined | null): string {
  if (t === undefined || t === null || !Number.isFinite(t)) return "—";
  if (Math.abs(t) < 0.005) return "0.00 m (Even)";
  return `${Math.abs(t).toFixed(2)} m ${t > 0 ? "by Stern" : "by Head"}`;
}

export function calcQM(da: number, dm: number, df: number): number {
  if (!Number.isFinite(da) || !Number.isFinite(dm) || !Number.isFinite(df)) return NaN;
  return (da + 6 * dm + df) / 8.0;
}

export function dirSign(d: TrimDir): number {
  return d === "HEAD" ? -1 : d === "EVEN" ? 0 : 1;
}

export function formatNiceDate(str: string | undefined): string {
  const s = String(str || "").trim();
  if (!s) return "-";
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(s);
  if (!m) return s;
  const months = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];
  const mo = Number(m[2]) - 1;
  if (mo < 0 || mo > 11) return s;
  return `${Number(m[3])} ${months[mo]} ${m[1]}`;
}

export function formatMarkOffsetNote(sv: SurveyStageInput | undefined, label: string): string {
  if (!sv || !sv.ab) return "";
  const { fwd, mid, aft } = sv.ab;
  const txt = fwd === mid && mid === aft ? `Set ${aft}` : `F:${fwd} / M:${mid} / A:${aft}`;
  return label ? `${label}: ${txt}` : `Mark offset: ${txt} (FWD / MID / AFT)`;
}
