# Mariner's Draft & Trim (v4.0 — Rust Core + Native Android/iOS)

Offline bulk carrier operational suite for **Draft Survey**, **Cargo Trimming (Even-Keel Hydrostatics)**, and **Voyage Loadable Quantity** — powered by a shared **Rust calculation & PDF engine** (`rust/`) exposed via **UniFFI** to **Android (Jetpack Compose)** and **iOS/iPadOS (SwiftUI)** with **EN / VI bilingual UI**, plus the legacy **Web/PWA** browser fallback.

---

## Architecture (Option 4A: Rust Core + Native UI)

```text
rust/
├── crates/maritime-core/   # Pure Rust engines: Hydrostatics, Draft Survey (Nemoto),
│                           # CSV LCF Mapper, 2H/3H Trimming + Newton 2×2, Pouring Simulator,
│                           # Voyage Loadable Multi-Port ROB, Presets & MV Meridian Demo
├── crates/maritime-pdf/    # Pure Rust offline A4 Portrait vector PDF generator
└── crates/maritime-ffi/    # UniFFI bindings (Kotlin + Swift) & uniffi-bindgen CLI

app/                        # Native Android app (Jetpack Compose Material 3, EN/VI, Day/Night)
ios/                        # Native iOS/iPadOS app (SwiftUI, EN/VI, Day/Night, XCFramework)
web/ + docs/                # Preserved browser/PWA offline fallback (GitHub Pages)
```

---

## Key Features

- **Draft Survey (Initial / Intermediate / Final):**
  - Perpendicular draft corrections (AP/MP/FP) with A/B draft mark sets and geometric LBM validation
  - Quarter Mean (QM), Hog/Sag deflection, Keel thickness deduction
  - Even-Keel Hydrostatic interpolation (CSV/TXT auto-mapper + 2-block Manual entry), Nemoto 1st & 2nd Trim Corrections, Density correction, Deductibles, DWT, Constant
  - Unified Rust one-page A4 maritime vector PDF report & plain-text export (100% offline)
- **Cargo Trimming (2-Hold & 3-Hold):**
  - Full-resolution Even-Keel Trimming Table & live QM lookup
  - Auto (from Draft Survey), Manual, and Max Midship Draft (Loadline) solvers with nonlinear Newton 1D/2×2 refinement and order-invariant 16-step pouring sequence simulator
  - Native Canvas bulk carrier side profile (2–12 holds) with real-time trim tilt
- **Voyage Loadable Quantity & Multi-Port ROB:**
  - Multi-port POL / Load Fixed / Pass / Multi-POD partial discharge modeling
  - Fuel (HSFO / VLSFO / LSMGO) & Fresh Water ROB tracking with ECA-only reserve, max FW tank capacity bisection, and Sea Loadline + DWA / Sag allowance
  - Hold cubic capacity & stowage factor constraints
- **Bilingual UI (English / Vietnamese) & Day Maritime / Night Bridge Mode**

---

## Local Build & Test

### 1. Rust Core, PDF & UniFFI Tests
```bash
cd rust
cargo test --workspace
```

### 2. Android Native Compose APK (requires Android NDK)
```bash
bash scripts/build_rust_android.sh
bash ./gradlew test assembleDebug assembleRelease
```

### 3. iOS / iPadOS SwiftUI IPA (macOS + Xcode + XcodeGen)
```bash
bash scripts/build_rust_ios.sh
cd ios && xcodegen generate
```

### 4. Browser / PWA Fallback (GitHub Pages)
```bash
npm --prefix web ci
npm --prefix web run typecheck
npm --prefix web run build
python3 scripts/build_liquid_glass.py
```

---

## Formula Reference

See [DRAFT_SURVEY_AND_TRIMMING_FORMULAS.md](DRAFT_SURVEY_AND_TRIMMING_FORMULAS.md) for the complete mathematical specification of Draft Survey, Cargo Trimming, and Voyage Loadable calculations.
