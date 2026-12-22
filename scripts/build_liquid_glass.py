#!/usr/bin/env python3
"""
Builds app/src/main/assets/index.html by combining:
  - web/src/app-template.html (original app markup, menus, buttons & formulas untouched)
  - web/dist/liquid-glass-ui.css (Tailwind CSS v4 + Liquid Glass theme)
  - web/dist/liquid-glass-ui.iife.js (React 19 + unmodified components/liquid-glass/ WebGL2 runtime)

Then delegates to scripts/build_web_pwa.py to sync:
  - docs/index.html
  - ios/DraftTrim/Web/index.html
  - draft-survey-cargo-trimming.html
"""
from pathlib import Path
import re
import subprocess
import sys

ROOT = Path(__file__).resolve().parent.parent
TEMPLATE = ROOT / "web" / "src" / "app-template.html"
DIST_CSS = ROOT / "web" / "dist" / "liquid-glass-ui.css"
DIST_JS = ROOT / "web" / "dist" / "liquid-glass-ui.iife.js"
OUT_HTML = ROOT / "app" / "src" / "main" / "assets" / "index.html"


def escape_inline_script(js: str) -> str:
    # Prevent accidental </script> termination inside inline classic <script> regardless of casing
    return re.sub(r"</(script)", r"<\/\1", js, flags=re.IGNORECASE)


def main() -> None:
    if not TEMPLATE.exists():
        raise FileNotFoundError(f"Missing template: {TEMPLATE}")
    if not DIST_CSS.exists() or not DIST_JS.exists():
        raise FileNotFoundError("Missing web/dist build outputs. Run `npm run build` inside web/ first.")

    tpl = TEMPLATE.read_text(encoding="utf-8")
    css = DIST_CSS.read_text(encoding="utf-8")
    js = escape_inline_script(DIST_JS.read_text(encoding="utf-8"))

    assert "<!-- LIQUID_GLASS_CSS_SLOT -->" in tpl, "Missing LIQUID_GLASS_CSS_SLOT"
    assert "<!-- LIQUID_GLASS_JS_SLOT -->" in tpl, "Missing LIQUID_GLASS_JS_SLOT"
    assert "<!-- PWA_MANIFEST_SLOT -->" in tpl, "Missing PWA_MANIFEST_SLOT"
    assert "/* PWA_SW_SLOT */" in tpl, "Missing PWA_SW_SLOT"
    assert "<!-- SEASONAL_EFFECTS_CSS_SLOT -->" in tpl, "Missing SEASONAL_EFFECTS_CSS_SLOT"
    assert "<!-- SEASONAL_EFFECTS_JS_SLOT -->" in tpl, "Missing SEASONAL_EFFECTS_JS_SLOT"

    html = tpl.replace(
        "<!-- LIQUID_GLASS_CSS_SLOT -->",
        f'<style id="liquidGlassStyles">\n{css}\n</style>',
        1,
    ).replace(
        "<!-- LIQUID_GLASS_JS_SLOT -->",
        f'<script id="liquidGlassBundle">\n{js}\n</script>',
        1,
    )

    OUT_HTML.write_text(html, encoding="utf-8")
    print(f"Built {OUT_HTML.relative_to(ROOT)} ({len(html):,} chars | CSS {len(css):,} | JS {len(js):,})")

    # Sync docs/index.html, ios/DraftTrim/Web/index.html, and draft-survey-cargo-trimming.html
    subprocess.run([sys.executable, str(ROOT / "scripts" / "build_web_pwa.py")], check=True)


if __name__ == "__main__":
    main()
