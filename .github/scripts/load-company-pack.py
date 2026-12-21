#!/usr/bin/env python3
"""Load deploy/companies/<slug>/company.json and print KEY=value lines.

Usage:
  python .github/scripts/load-company-pack.py [slug]
  COMPANY_SLUG=amenouveve-yaveh python .github/scripts/load-company-pack.py --shell
"""
from __future__ import annotations

import json
import os
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
DEFAULT_SLUG = "amenouveve-yaveh"


def pack_path(slug: str) -> Path:
    return ROOT / "deploy" / "companies" / slug / "company.json"


def load(slug: str) -> dict:
    path = pack_path(slug)
    if not path.is_file():
        raise SystemExit(f"Company pack not found: {path}")
    data = json.loads(path.read_text(encoding="utf-8"))
    if data.get("slug") != slug:
        raise SystemExit(f"Pack slug mismatch: file says {data.get('slug')}, asked {slug}")
    return data


def shell_exports(data: dict) -> str:
    mapping = {
        "COMPANY_SLUG": data["slug"],
        "COMPANY_NAME": data["companyName"],
        "COMPANY_SHORT_NAME": data["shortName"],
        "APK_LABEL_CUSTOMER": data["apkLabelCustomer"],
        "APK_LABEL_MOBILE": data["apkLabelMobile"],
        "ICON_BACKGROUND": data["iconBackground"],
        "CUSTOMER_ICONS": data["customerIcons"],
        "MOBILE_ICONS": data["mobileIcons"],
        "SUPPORT_EMAIL": data.get("supportEmail", ""),
        "LICENCE_SOCIETY": data.get("licenceSociety", data["companyName"]),
        "PRIMARY_COLOR": data.get("primaryColor", ""),
        "SECONDARY_COLOR": data.get("secondaryColor", ""),
        "ACCENT_COLOR": data.get("accentColor", ""),
        "SIDEBAR_BG_COLOR": data.get("sidebarBgColor", ""),
        "SIDEBAR_TEXT_COLOR": data.get("sidebarTextColor", ""),
        "BACKGROUND_COLOR": data.get("backgroundColor", ""),
    }
    lines = []
    for key, value in mapping.items():
        escaped = str(value).replace("'", "'\\''")
        lines.append(f"{key}='{escaped}'")
    return "\n".join(lines)


def main() -> None:
    args = [arg for arg in sys.argv[1:] if arg != "--shell"]
    shell = "--shell" in sys.argv[1:]
    slug = args[0] if args else os.environ.get("COMPANY_SLUG", DEFAULT_SLUG)
    data = load(slug)
    if shell:
        print(shell_exports(data))
    else:
        json.dump(data, sys.stdout, ensure_ascii=False, indent=2)
        print()


if __name__ == "__main__":
    main()
