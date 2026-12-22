#!/usr/bin/env python3
"""
Synchronizes the built Android/core HTML bundle (app/src/main/assets/index.html,
generated from the upstream source of truth web/src/app-template.html via
scripts/build_liquid_glass.py) together with docs/seasonal-effects.{css,js} into:
  1. docs/index.html (iOS / iPadOS / Browser installable Offline PWA for GitHub Pages,
     linking external ./seasonal-effects.css and ./seasonal-effects.js precached by sw.js)
  2. app/src/main/assets/index.html (Android WebView bundle with seasonal assets inlined)
  3. ios/DraftTrim/Web/index.html (Native iOS / iPadOS Swift WKWebView .ipa bundle)
  4. draft-survey-cargo-trimming.html (standalone single-file offline HTML)
"""
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "app" / "src" / "main" / "assets" / "index.html"
DOCS_HTML = ROOT / "docs" / "index.html"
SEASONAL_CSS = ROOT / "docs" / "seasonal-effects.css"
SEASONAL_JS = ROOT / "docs" / "seasonal-effects.js"
IOS_HTML = ROOT / "ios" / "DraftTrim" / "Web" / "index.html"
STANDALONE_TARGETS = [
    ROOT / "draft-survey-cargo-trimming.html",
    IOS_HTML,
]

PWA_MANIFEST_TAGS = (
    '<link rel="manifest" href="./manifest.webmanifest" />\n'
    '<link rel="apple-touch-icon" sizes="180x180" href="./icons/apple-touch-icon.png" />'
)

PWA_SW_SCRIPT = """if ("serviceWorker" in navigator && (location.protocol === "https:" || location.hostname === "localhost" || location.hostname === "127.0.0.1")) {
    window.addEventListener("load", () => {
      navigator.serviceWorker.register("./sw.js").then((reg) => {
        reg.update().catch(() => {});
      }).catch(() => {});
      navigator.serviceWorker.ready.then(() => {
        const badge = $("pwaOfflineBadge");
        if (badge) badge.innerHTML = '<span class="pwa-status-pill">● Offline Ready (PWA)</span>';
      }).catch(() => {});
    });
  }"""

PWA_SEASONAL_CSS_TAG = '<link rel="stylesheet" href="./seasonal-effects.css" />'
PWA_SEASONAL_JS_TAG = '<script src="./seasonal-effects.js" defer></script>'

SEASONAL_CSS_RE = re.compile(
    r"<!-- SEASONAL_EFFECTS_CSS_SLOT -->|<!-- SEASONAL_EFFECTS_CSS_START -->.*?<!-- SEASONAL_EFFECTS_CSS_END -->",
    flags=re.S,
)
SEASONAL_JS_RE = re.compile(
    r"<!-- SEASONAL_EFFECTS_JS_SLOT -->|<!-- SEASONAL_EFFECTS_JS_START -->.*?<!-- SEASONAL_EFFECTS_JS_END -->",
    flags=re.S,
)


def escape_inline_script(js: str) -> str:
    return re.sub(r"</(script)", r"<\/\1", js, flags=re.IGNORECASE)


def replace_once(pattern: re.Pattern[str], html: str, replacement: str, label: str) -> str:
    updated, count = pattern.subn(lambda _: replacement, html, count=1)
    assert count == 1, f"Missing {label} in source HTML"
    return updated


def main() -> None:
    if not SEASONAL_CSS.exists():
        raise FileNotFoundError(f"Missing seasonal stylesheet: {SEASONAL_CSS}")
    if not SEASONAL_JS.exists():
        raise FileNotFoundError(f"Missing seasonal script: {SEASONAL_JS}")

    html = SRC.read_text(encoding="utf-8")
    assert "<!-- PWA_MANIFEST_SLOT -->" in html, "Missing PWA_MANIFEST_SLOT in source HTML"
    assert "/* PWA_SW_SLOT */" in html, "Missing PWA_SW_SLOT in source HTML"

    seasonal_css = SEASONAL_CSS.read_text(encoding="utf-8").strip()
    seasonal_js = escape_inline_script(SEASONAL_JS.read_text(encoding="utf-8").strip())

    inline_seasonal_css = (
        "<!-- SEASONAL_EFFECTS_CSS_START -->\n"
        f'<style id="seasonalEffectsStyles">\n{seasonal_css}\n</style>\n'
        "<!-- SEASONAL_EFFECTS_CSS_END -->"
    )
    inline_seasonal_js = (
        "<!-- SEASONAL_EFFECTS_JS_START -->\n"
        f'<script id="seasonalEffectsScript">\n{seasonal_js}\n</script>\n'
        "<!-- SEASONAL_EFFECTS_JS_END -->"
    )

    # 1. Build docs/index.html (Full PWA with external seasonal-effects.{css,js} precached by sw.js)
    pwa_html = (
        html.replace("<!-- PWA_MANIFEST_SLOT -->", PWA_MANIFEST_TAGS, 1)
            .replace("/* PWA_SW_SLOT */", PWA_SW_SCRIPT, 1)
    )
    pwa_html = replace_once(SEASONAL_CSS_RE, pwa_html, PWA_SEASONAL_CSS_TAG, "SEASONAL_EFFECTS_CSS_SLOT")
    pwa_html = replace_once(SEASONAL_JS_RE, pwa_html, PWA_SEASONAL_JS_TAG, "SEASONAL_EFFECTS_JS_SLOT")
    DOCS_HTML.parent.mkdir(parents=True, exist_ok=True)
    DOCS_HTML.write_text(pwa_html, encoding="utf-8")

    # 2. Update Android WebView bundle (keeps PWA slots as harmless comments, inlines seasonal assets)
    android_html = replace_once(SEASONAL_CSS_RE, html, inline_seasonal_css, "SEASONAL_EFFECTS_CSS_SLOT")
    android_html = replace_once(SEASONAL_JS_RE, android_html, inline_seasonal_js, "SEASONAL_EFFECTS_JS_SLOT")
    SRC.write_text(android_html, encoding="utf-8")

    # 3. Sync standalone single-file HTML copies & iOS WKWebView bundle (self-contained with inlined seasonal assets)
    standalone_html = (
        android_html.replace("<!-- PWA_MANIFEST_SLOT -->\n", "", 1)
            .replace("  /* PWA_SW_SLOT */\n", "", 1)
    )
    for target in STANDALONE_TARGETS:
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(standalone_html, encoding="utf-8")

    print(f"Built {DOCS_HTML.relative_to(ROOT)} ({len(pwa_html):,} chars)")
    print(f"Synced {SRC.relative_to(ROOT)} ({len(android_html):,} chars)")
    for target in STANDALONE_TARGETS:
        print(f"Synced {target.relative_to(ROOT)} ({len(standalone_html):,} chars)")


if __name__ == "__main__":
    main()
