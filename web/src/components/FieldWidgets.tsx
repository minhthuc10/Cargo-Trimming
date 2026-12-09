import React from "react";

export function Panel({
  children,
  className = "",
}: {
  children: React.ReactNode;
  className?: string;
}) {
  return (
    <section
      className={`rounded-2xl border border-[var(--border)] bg-[var(--panel)] p-4 shadow-xs ${className}`}
    >
      {children}
    </section>
  );
}

export function SectionHeader({
  kicker,
  title,
  subtitle,
  right,
}: {
  kicker?: string;
  title: string;
  subtitle?: string;
  right?: React.ReactNode;
}) {
  return (
    <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
      <div className="min-w-0">
        {kicker && (
          <div className="text-[11px] font-bold tracking-wider uppercase text-[var(--navy)]">
            {kicker}
          </div>
        )}
        <h2 className="text-base font-bold text-[var(--text)] leading-tight">{title}</h2>
        {subtitle && (
          <p className="mt-0.5 text-xs text-[var(--text-muted)]">{subtitle}</p>
        )}
      </div>
      {right && <div className="flex items-center gap-2">{right}</div>}
    </div>
  );
}

export function NumInput({
  label,
  value,
  onChange,
  unit,
  placeholder = "0.00",
  signed = false,
  disabled = false,
  readOnly = false,
  className = "",
}: {
  label?: string;
  value: string;
  onChange?: (val: string) => void;
  unit?: string;
  placeholder?: string;
  signed?: boolean;
  disabled?: boolean;
  readOnly?: boolean;
  className?: string;
}) {
  return (
    <label className={`flex flex-col gap-1 min-w-0 ${className}`}>
      {label && (
        <span className="text-[11px] font-semibold tracking-wide text-[var(--text-muted)] truncate">
          {label}
        </span>
      )}
      <div
        className={`flex h-10 items-center rounded-xl border border-[var(--border)] bg-[var(--bg)] px-3 transition-colors focus-within:border-[var(--navy)] focus-within:ring-2 focus-within:ring-[var(--navy)]/20 ${
          disabled || readOnly ? "opacity-75" : ""
        }`}
      >
        <input
          type="text"
          inputMode={signed ? "text" : "decimal"}
          value={value}
          readOnly={readOnly}
          disabled={disabled}
          placeholder={placeholder}
          onChange={(e) => onChange?.(e.target.value)}
          className="font-mono-num w-full min-w-0 bg-transparent text-sm font-semibold text-[var(--text)] outline-none placeholder:text-[var(--text-muted)]/50"
        />
        {unit && (
          <span className="ml-1.5 shrink-0 text-[11px] font-semibold text-[var(--text-muted)]">
            {unit}
          </span>
        )}
      </div>
    </label>
  );
}

export function LedgerRow({
  label,
  value,
  tone = "plain",
  sub,
}: {
  label: string;
  value: string;
  tone?: "plain" | "navy" | "amber" | "green";
  sub?: string;
}) {
  const toneCls =
    tone === "navy"
      ? "bg-sky-500/12 text-sky-900 dark:text-sky-200 font-bold rounded-xl px-3 my-1"
      : tone === "amber"
        ? "bg-amber-500/15 text-amber-950 dark:text-amber-200 font-bold rounded-xl px-3 my-1"
        : tone === "green"
          ? "bg-emerald-500/12 text-emerald-950 dark:text-emerald-200 font-bold rounded-xl px-3 my-1"
          : "border-b border-[var(--border)]/60 last:border-b-0 px-1";

  return (
    <div className={`flex items-center justify-between gap-3 py-2 text-sm ${toneCls}`}>
      <div className="min-w-0">
        <div className={tone === "plain" ? "text-[var(--text-muted)]" : ""}>{label}</div>
        {sub && <div className="text-[11px] text-[var(--text-muted)]">{sub}</div>}
      </div>
      <div className="font-mono-num shrink-0 font-semibold text-right">{value}</div>
    </div>
  );
}

export function StatusBanner({
  kind = "info",
  children,
}: {
  kind?: "info" | "warn" | "error" | "success";
  children: React.ReactNode;
}) {
  const cls =
    kind === "error"
      ? "border-red-500/35 bg-red-500/10 text-red-900 dark:text-red-200"
      : kind === "warn"
        ? "border-amber-500/40 bg-amber-500/12 text-amber-950 dark:text-amber-200"
        : kind === "success"
          ? "border-emerald-500/35 bg-emerald-500/10 text-emerald-950 dark:text-emerald-200"
          : "border-sky-500/35 bg-sky-500/10 text-sky-950 dark:text-sky-200";
  return (
    <div className={`rounded-xl border px-3 py-2.5 text-xs font-medium leading-relaxed ${cls}`}>
      {children}
    </div>
  );
}
