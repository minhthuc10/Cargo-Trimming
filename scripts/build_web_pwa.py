#!/usr/bin/env python3
"""
Synchronizes the single source of truth (app/src/main/assets/index.html) into:
  1. docs/index.html (iOS / iPadOS / Browser installable Offline PWA for GitHub Pages)
  2. ios/DraftTrim/Web/index.html (Native iOS / iPadOS Swift WKWebView .ipa bundle)
  3. draft-survey-cargo-trimming.html (standalone offline HTML file)
"""
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
WEB_DIST = ROOT / "web" / "dist" / "index.html"
SRC = ROOT / "app" / "src" / "main" / "assets" / "index.html"
DOCS_HTML = ROOT / "docs" / "index.html"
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
        const badge = document.getElementById("pwaOfflineBadge");
        if (badge) badge.textContent = "● Offline Ready (PWA)";
        reg.update().catch(() => {});
      }).catch(() => {});
    });
  }"""


def main() -> None:
    if WEB_DIST.exists():
        html = WEB_DIST.read_text(encoding="utf-8")
        SRC.parent.mkdir(parents=True, exist_ok=True)
        SRC.write_text(html, encoding="utf-8")
        print(f"Synced {SRC.relative_to(ROOT)} from {WEB_DIST.relative_to(ROOT)} ({len(html):,} chars)")
    else:
        html = SRC.read_text(encoding="utf-8")
    assert "<!-- PWA_MANIFEST_SLOT -->" in html, "Missing PWA_MANIFEST_SLOT in source HTML"
    assert "/* PWA_SW_SLOT */" in html, "Missing PWA_SW_SLOT in source HTML"

    # 1. Build docs/index.html (Full PWA with manifest, apple-touch-icon, and Service Worker)
    pwa_html = (
        html.replace("<!-- PWA_MANIFEST_SLOT -->", PWA_MANIFEST_TAGS, 1)
            .replace("/* PWA_SW_SLOT */", PWA_SW_SCRIPT, 1)
    )
    DOCS_HTML.parent.mkdir(parents=True, exist_ok=True)
    DOCS_HTML.write_text(pwa_html, encoding="utf-8")

    # 2. Sync standalone single-file HTML copies & iOS WKWebView bundle
    standalone_html = (
        html.replace("<!-- PWA_MANIFEST_SLOT -->\n", "", 1)
            .replace("  /* PWA_SW_SLOT */\n", "", 1)
    )
    for target in STANDALONE_TARGETS:
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(standalone_html, encoding="utf-8")

    print(f"Built {DOCS_HTML.relative_to(ROOT)} ({len(pwa_html):,} chars)")
    for target in STANDALONE_TARGETS:
        print(f"Synced {target.relative_to(ROOT)} ({len(standalone_html):,} chars)")


if __name__ == "__main__":
    main()
