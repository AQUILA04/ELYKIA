#!/usr/bin/env python3
"""
CI design-token ratchet guard for Frontend Angular 21 (ELYKIA):
1. Enforces ZERO hardcoded hex colors and ZERO literal font-family declarations
   in strict token-only zones (`shared/ui/`, `layout/module-rail/`, `layout/module-menu/`,
   `layout/shell/`, `layout/header/`).
2. Enforces a ratchet against `.github/design-tokens-baseline.json`: the count of hardcoded
   hex colors and literal font-family declarations may only stay equal or decrease in each
   `features/<domain>/`, each `layout/<dir>/`, each `shared/<dir>/` and in `core/`.

Scanned files: `.scss`, `.css`, `.html` and `.ts` (inline component styles and templates),
except `*.spec.ts` and the files allowed to hold raw values (see ALLOWED_RAW_VALUE_FILES).

Usage:
  python .github/scripts/check-frontend-design-tokens.py
  python .github/scripts/check-frontend-design-tokens.py --update-baseline
"""

from __future__ import annotations

import argparse
import json
import re
import sys
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[2]
FRONTEND_APP = REPO_ROOT / "frontend" / "src" / "app"
FEATURES_DIR = FRONTEND_APP / "features"
BASELINE_FILE = REPO_ROOT / ".github" / "design-tokens-baseline.json"

# Zones where hardcoded colors and literal font-family declarations are strictly forbidden (0 allowed).
STRICT_ZONES = (
    FRONTEND_APP / "shared" / "ui",
    FRONTEND_APP / "layout" / "module-rail",
    FRONTEND_APP / "layout" / "module-menu",
    FRONTEND_APP / "layout" / "shell",
    FRONTEND_APP / "layout" / "header",
)

# Directories under the ratchet besides features/<domain> (one baseline entry per sub-directory).
RATCHET_PARENTS = ("layout", "shared")
RATCHET_SINGLE = ("core",)

# The only app files allowed to hold raw brand values (default palette and token derivation).
ALLOWED_RAW_VALUE_FILES = {
    FRONTEND_APP / "core" / "utils" / "color-palette.util.ts",
}

SCANNED_SUFFIXES = (".scss", ".css", ".html", ".ts")

HEX_COLOR_RE = re.compile(r"#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})\b")
FONT_FAMILY_LINE_RE = re.compile(r"font-family\s*:\s*([^;}{]+)", re.IGNORECASE)
CSS_COMMENT_RE = re.compile(r"/\*.*?\*/", re.DOTALL)
LINE_COMMENT_RE = re.compile(r"//[^\n]*")


def strip_comments(text: str, suffix: str) -> str:
    cleaned = CSS_COMMENT_RE.sub("", text)
    if suffix in (".scss", ".css", ".ts"):
        cleaned = LINE_COMMENT_RE.sub("", cleaned)
    return cleaned


def is_allowed_font_family(value: str) -> bool:
    v = value.strip()
    if "var(--ely-font-" in v or "var(--font-" in v:
        return True
    if "Material Symbols" in v or "Material Icons" in v:
        return True
    if v.lower() in ("inherit", "initial", "unset"):
        return True
    return False


def count_violations_in_file(path: Path) -> tuple[int, int]:
    raw = path.read_text(encoding="utf-8", errors="ignore")
    cleaned = strip_comments(raw, path.suffix.lower())

    hex_count = len(HEX_COLOR_RE.findall(cleaned))
    font_count = 0
    for match in FONT_FAMILY_LINE_RE.finditer(cleaned):
        if not is_allowed_font_family(match.group(1)):
            font_count += 1
    return hex_count, font_count


def scan_directory(directory: Path) -> tuple[int, int]:
    if not directory.is_dir():
        return 0, 0
    total_hex = 0
    total_font = 0
    for file_path in sorted(directory.rglob("*")):
        if not file_path.is_file():
            continue
        if file_path.suffix.lower() not in SCANNED_SUFFIXES:
            continue
        if file_path.name.endswith(".spec.ts") or file_path in ALLOWED_RAW_VALUE_FILES:
            continue
        h, f = count_violations_in_file(file_path)
        total_hex += h
        total_font += f
    return total_hex, total_font


def collect_feature_counts() -> dict[str, dict[str, int]]:
    counts: dict[str, dict[str, int]] = {}
    if not FEATURES_DIR.is_dir():
        return counts
    for domain_dir in sorted(d for d in FEATURES_DIR.iterdir() if d.is_dir()):
        h, f = scan_directory(domain_dir)
        counts[domain_dir.name] = {"hex": h, "fontFamily": f}
    return counts


def collect_area_counts() -> dict[str, dict[str, int]]:
    counts: dict[str, dict[str, int]] = {}
    for parent in RATCHET_PARENTS:
        base = FRONTEND_APP / parent
        if not base.is_dir():
            continue
        for sub in sorted(d for d in base.iterdir() if d.is_dir()):
            h, f = scan_directory(sub)
            counts[f"{parent}/{sub.name}"] = {"hex": h, "fontFamily": f}
    for single in RATCHET_SINGLE:
        h, f = scan_directory(FRONTEND_APP / single)
        counts[single] = {"hex": h, "fontFamily": f}
    return counts


def ratchet_errors(prefix: str, current_counts: dict, baseline_counts: dict) -> list[str]:
    errors: list[str] = []
    for name, current in current_counts.items():
        ref = baseline_counts.get(name, {"hex": 0, "fontFamily": 0})
        if current["hex"] > ref["hex"]:
            errors.append(
                f"{prefix}{name} : hausse des couleurs hexadécimales en dur "
                f"({ref['hex']} -> {current['hex']}). Utiliser les tokens --ely-*."
            )
        if current["fontFamily"] > ref["fontFamily"]:
            errors.append(
                f"{prefix}{name} : hausse des font-family littéraux "
                f"({ref['fontFamily']} -> {current['fontFamily']}). Utiliser var(--ely-font-*)."
            )
    return errors


def main() -> int:
    parser = argparse.ArgumentParser(description="Check frontend design token ratchet.")
    parser.add_argument(
        "--update-baseline",
        action="store_true",
        help="Regenerate .github/design-tokens-baseline.json from current counts.",
    )
    args = parser.parse_args()

    feature_counts = collect_feature_counts()
    area_counts = collect_area_counts()

    if args.update_baseline:
        total_hex = sum(v["hex"] for v in feature_counts.values())
        total_font = sum(v["fontFamily"] for v in feature_counts.values())
        payload = {
            "description": "Ratchet baseline for hardcoded hex colors and literal font-family in frontend/src/app (features/*, layout/*, shared/*, core). Values may only decrease.",
            "totals": {"hex": total_hex, "fontFamily": total_font},
            "features": feature_counts,
            "areas": area_counts,
        }
        BASELINE_FILE.write_text(json.dumps(payload, indent=2, sort_keys=True) + "\n", encoding="utf-8")
        print(
            f"Updated {BASELINE_FILE.relative_to(REPO_ROOT)} "
            f"(totals: {total_hex} hex, {total_font} font-family across {len(feature_counts)} features)."
        )
        return 0

    errors: list[str] = []

    # 1. Strict 0-tolerance zones
    for zone in STRICT_ZONES:
        if not zone.is_dir():
            continue
        h, f = scan_directory(zone)
        rel = zone.relative_to(REPO_ROOT).as_posix()
        if h > 0:
            errors.append(
                f"Zone stricte {rel} : {h} couleur(s) hexadécimale(s) en dur détectée(s). "
                "Utiliser uniquement les tokens sémantiques --ely-*."
            )
        if f > 0:
            errors.append(
                f"Zone stricte {rel} : {f} déclaration(s) font-family littérale(s) détectée(s). "
                "Utiliser var(--ely-font-sans) ou var(--ely-font-mono)."
            )

    # 2. Ratchet against baseline for features/*
    if not BASELINE_FILE.is_file():
        errors.append(
            f"Fichier de référence manquant : {BASELINE_FILE.relative_to(REPO_ROOT)}. "
            "Lancer avec --update-baseline."
        )
    else:
        baseline = json.loads(BASELINE_FILE.read_text(encoding="utf-8"))
        errors += ratchet_errors("features/", feature_counts, baseline.get("features", {}))
        errors += ratchet_errors("", area_counts, baseline.get("areas", {}))

    if errors:
        print("::error::Violation(s) du garde-fou design tokens (--ely-*) :", file=sys.stderr)
        for err in errors:
            print(f"  - {err}", file=sys.stderr)
        return 1

    total_hex = sum(v["hex"] for v in feature_counts.values())
    total_font = sum(v["fontFamily"] for v in feature_counts.values())
    print(
        f"Frontend design-tokens ratchet passed "
        f"(strict zones: 0 violations; features total: {total_hex} hex, {total_font} font-family)."
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
