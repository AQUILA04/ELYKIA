#!/usr/bin/env python3
"""Substitute company tokens in the MkDocs sources for one deployment.

Run from repo root:
  python user-guide/apply_company_name.py
  python user-guide/apply_company_name.py --slug amenouveve-yaveh

Writes user-guide/.generated/{docs,mkdocs.yml}. Then:
  python -m mkdocs build -f user-guide/.generated/mkdocs.yml -d ../../frontend/src/user-guide
"""
from __future__ import annotations

import argparse
import json
import os
import shutil
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
GUIDE = Path(__file__).resolve().parent
DOCS = GUIDE / "docs"
MKDOCS = GUIDE / "mkdocs.yml"
OUT = GUIDE / ".generated"
DEFAULT_SLUG = "amenouveve-yaveh"


def load_pack(slug: str) -> dict:
    path = ROOT / "deploy" / "companies" / slug / "company.json"
    if not path.is_file():
        raise SystemExit(f"Company pack not found: {path}")
    data = json.loads(path.read_text(encoding="utf-8"))
    if data.get("slug") != slug:
        raise SystemExit(f"Pack slug mismatch: file says {data.get('slug')}, asked {slug}")
    return data


def replacements(pack: dict) -> dict[str, str]:
    return {
        "{{COMPANY_NAME}}": pack["companyName"],
        "{{COMPANY_SHORT_NAME}}": pack.get("shortName") or pack["companyName"],
        "{{APK_LABEL}}": pack.get("apkLabelCustomer") or pack.get("shortName") or pack["companyName"],
        "{{CUSTOMER_HOST}}": pack.get("customerHost") or "",
        "{{WEBSITE_NAME}}": pack.get("websiteName") or pack.get("shortName") or pack["companyName"],
        "{{SUPPORT_EMAIL}}": pack.get("supportEmail") or "",
    }


def substitute(text: str, mapping: dict[str, str]) -> str:
    for token, value in mapping.items():
        text = text.replace(token, value)
    return text


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--slug", default=os.environ.get("COMPANY_SLUG", DEFAULT_SLUG))
    args = parser.parse_args()
    pack = load_pack(args.slug)
    mapping = replacements(pack)

    if OUT.exists():
        shutil.rmtree(OUT)
    generated_docs = OUT / "docs"
    shutil.copytree(DOCS, generated_docs)

    for path in generated_docs.rglob("*"):
        if path.is_file() and path.suffix.lower() in {".md", ".yml", ".yaml", ".html"}:
            path.write_text(substitute(path.read_text(encoding="utf-8"), mapping), encoding="utf-8")

    mkdocs_text = substitute(MKDOCS.read_text(encoding="utf-8"), mapping)
    if "docs_dir:" not in mkdocs_text:
        mkdocs_text = "docs_dir: docs\n" + mkdocs_text
    (OUT / "mkdocs.yml").write_text(mkdocs_text, encoding="utf-8")
    print(f"Generated user-guide/.generated for {pack['companyName']}")


if __name__ == "__main__":
    main()
