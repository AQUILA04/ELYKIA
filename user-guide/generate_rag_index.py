#!/usr/bin/env python3
"""Generate backend/src/main/resources/ai/user-guide-index.json from user-guide/docs.

Run from repo root:
  python user-guide/generate_rag_index.py
"""

from __future__ import annotations

import json
import os
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
DOCS = Path(__file__).resolve().parent / "docs"
OUT = ROOT / "backend" / "src" / "main" / "resources" / "ai" / "user-guide-index.json"
DEFAULT_SLUG = "amenouveve-yaveh"


def company_replacements() -> dict[str, str]:
    slug = os.environ.get("COMPANY_SLUG", DEFAULT_SLUG)
    pack_path = ROOT / "deploy" / "companies" / slug / "company.json"
    if not pack_path.is_file():
        return {
            "{{COMPANY_NAME}}": "AMENOUVEVE-YAVEH",
            "{{COMPANY_SHORT_NAME}}": "Amenouveve-yaveh",
            "{{APK_LABEL}}": "Amenouveve-yaveh",
            "{{CUSTOMER_HOST}}": "clients.amenouveve-yaveh.com",
            "{{WEBSITE_NAME}}": "Aménouvévé-Yaveh",
            "{{SUPPORT_EMAIL}}": "support@optimizesolux.com",
        }
    pack = json.loads(pack_path.read_text(encoding="utf-8"))
    return {
        "{{COMPANY_NAME}}": pack["companyName"],
        "{{COMPANY_SHORT_NAME}}": pack.get("shortName") or pack["companyName"],
        "{{APK_LABEL}}": pack.get("apkLabelCustomer") or pack.get("shortName") or pack["companyName"],
        "{{CUSTOMER_HOST}}": pack.get("customerHost") or "",
        "{{WEBSITE_NAME}}": pack.get("websiteName") or pack.get("shortName") or pack["companyName"],
        "{{SUPPORT_EMAIL}}": pack.get("supportEmail") or "",
    }


def apply_company_tokens(text: str) -> str:
    for token, value in company_replacements().items():
        text = text.replace(token, value)
    return text

SKIP_DIR_NAMES = {"print_versions"}
# Legacy / duplicate entry points superseded by profile guides
SKIP_FILES = {
    "commercial.md",  # superseded by commercial/
    "reporting.md",  # superseded by commercial/reporting + manager/reporting_config
    "tontine.md",  # superseded by commercial/tontine + manager/finance
    "logistics.md",  # superseded by storekeeper guides
}

ROLE_BY_PREFIX = {
    "recovery-manager": ["recovery_manager", "manager"],
    "commercial": ["commercial", "manager"],
    "manager": ["manager"],
    "storekeeper": ["storekeeper", "manager"],
    "customer": ["client", "customer", "manager"],
    "admin": ["admin"],
    "secretary": ["secretary", "manager"],
}

MAX_CHUNK_CHARS = 2200
MIN_SECTION_CHARS = 120


def strip_markdown(text: str) -> str:
    text = re.sub(r"<!--.*?-->", " ", text, flags=re.DOTALL)
    text = re.sub(r"```.*?```", " ", text, flags=re.DOTALL)
    text = re.sub(r"`([^`]+)`", r"\1", text)
    text = re.sub(r"!\[([^\]]*)\]\([^)]+\)", r"\1", text)
    text = re.sub(r"\[([^\]]+)\]\([^)]+\)", r"\1", text)
    text = re.sub(r"(?m)^\s{0,3}#{1,6}\s*", "", text)
    text = re.sub(r"(?m)^\s*>\s?", "", text)
    text = re.sub(r"(?m)^\s*[-*+]\s+", "", text)
    text = re.sub(r"(?m)^\s*\d+\.\s+", "", text)
    text = re.sub(r"[|*]", " ", text)
    text = re.sub(r"[ \t]+", " ", text)
    text = re.sub(r"\n{3,}", "\n\n", text)
    return text.strip()


def roles_for(rel: Path) -> list[str]:
    parts = rel.as_posix().split("/")
    if parts[0] in ROLE_BY_PREFIX:
        return list(ROLE_BY_PREFIX[parts[0]])
    if rel.name == "administration.md":
        return ["admin", "manager"]
    if rel.name == "daily-cycle.md":
        return ["commercial", "manager", "storekeeper"]
    if rel.name == "index.md" and len(parts) == 1:
        return ["commercial", "manager", "storekeeper", "recovery_manager", "admin"]
    return ["manager"]


def html_path(rel: Path) -> str:
    if rel.name == "index.md":
        if len(rel.parts) == 1:
            return "/user-guide/index.html"
        parent = "/".join(rel.parts[:-1])
        return f"/user-guide/{parent}/index.html"
    stem = rel.with_suffix(".html").as_posix()
    return f"/user-guide/{stem}"


def chunk_id(rel: Path, section: str | None) -> str:
    base = rel.with_suffix("").as_posix().replace("/", "_").replace("-", "_")
    if rel.name == "index.md":
        base = "_".join(rel.parts[:-1]) if len(rel.parts) > 1 else "home"
        if not base:
            base = "home"
    if not section:
        return base
    slug = re.sub(r"[^a-z0-9]+", "_", section.lower())
    slug = re.sub(r"_+", "_", slug).strip("_")[:48]
    return f"{base}__{slug}" if slug else base


def split_sections(md: str) -> list[tuple[str | None, str]]:
    lines = md.splitlines()
    title = None
    body_start = 0
    for i, line in enumerate(lines):
        m = re.match(r"^#\s+(.+)$", line.strip())
        if m:
            title = m.group(1).strip()
            body_start = i + 1
            break

    body = "\n".join(lines[body_start:])
    parts = re.split(r"(?m)^(##\s+.+)$", body)
    if len(parts) == 1:
        return [(None, md)]

    sections: list[tuple[str | None, str]] = []
    # preamble before first ##
    preamble = parts[0].strip()
    if preamble:
        sections.append((None, f"# {title}\n\n{preamble}" if title else preamble))

    for i in range(1, len(parts), 2):
        heading = re.sub(r"^##\s+", "", parts[i]).strip()
        content = parts[i + 1] if i + 1 < len(parts) else ""
        block = f"# {title}\n\n## {heading}\n{content}" if title else f"## {heading}\n{content}"
        sections.append((heading, block))
    return sections if sections else [(None, md)]


def split_plain(label: str | None, block: str) -> list[tuple[str | None, str]]:
    """A block still too long after the ### / #### split is cut on paragraphs, not truncated.

    Without this, the end of a long procedure (for example the tontine delivery steps)
    never reached the index.
    """
    plain = strip_markdown(block)
    if len(plain) <= MAX_CHUNK_CHARS:
        return [(label, plain)]
    parts: list[str] = []
    current = ""
    for paragraph in re.split(r"\n+", plain):
        paragraph = paragraph.strip()
        if not paragraph:
            continue
        candidate = f"{current}\n{paragraph}" if current else paragraph
        if len(candidate) <= MAX_CHUNK_CHARS:
            current = candidate
            continue
        if current:
            parts.append(current)
        current = paragraph if len(paragraph) <= MAX_CHUNK_CHARS else compress(paragraph)
    if current:
        parts.append(current)
    out: list[tuple[str | None, str]] = []
    for index, part in enumerate(parts):
        if index == 0:
            out.append((label, part))
        else:
            suffix = f"(suite {index})"
            out.append((f"{label} {suffix}" if label else suffix, part))
    return out


def compress(text: str, limit: int = MAX_CHUNK_CHARS) -> str:
    text = strip_markdown(text)
    if len(text) <= limit:
        return text
    cut = text[:limit]
    # break on sentence/word boundary
    for sep in (". ", " ; ", "\n", " "):
        idx = cut.rfind(sep)
        if idx > limit * 0.6:
            return cut[: idx + (1 if sep == ". " else 0)].strip() + "…"
    return cut.rstrip() + "…"


def iter_doc_files() -> list[Path]:
    files: list[Path] = []
    for path in sorted(DOCS.rglob("*.md")):
        rel = path.relative_to(DOCS)
        if any(part in SKIP_DIR_NAMES for part in rel.parts):
            continue
        if path.name in SKIP_FILES and len(rel.parts) == 1:
            continue
        files.append(path)
    return files


def build_index() -> list[dict]:
    chunks: list[dict] = []
    seen_ids: set[str] = set()

    for path in iter_doc_files():
        rel = path.relative_to(DOCS)
        raw = apply_company_tokens(path.read_text(encoding="utf-8"))
        page_title_match = re.search(r"(?m)^#\s+(.+)$", raw)
        page_title = page_title_match.group(1).strip() if page_title_match else rel.stem
        roles = roles_for(rel)
        path_url = html_path(rel)

        sections = split_sections(raw)
        plain_full = strip_markdown(raw)
        # Split by ## when the full page is long so later sections (e.g. carnet checks) are kept
        if len(sections) <= 1 or len(plain_full) <= MAX_CHUNK_CHARS:
            cid = chunk_id(rel, None)
            chunks.append(
                {
                    "id": cid,
                    "title": page_title,
                    "path": path_url,
                    "roles": roles,
                    "content": compress(raw),
                }
            )
            seen_ids.add(cid)
            continue

        for heading, block in sections:
            for base_label, emit_block in expand_long_block(page_title, heading, block):
              for label, content in split_plain(base_label, emit_block):
                if len(content) < MIN_SECTION_CHARS and label is not None:
                    continue
                title = f"{page_title} — {label}" if label else page_title
                cid = chunk_id(rel, label)
                if cid in seen_ids:
                    cid = f"{cid}_{len(seen_ids)}"
                seen_ids.add(cid)
                chunks.append(
                    {
                        "id": cid,
                        "title": title,
                        "path": path_url,
                        "roles": roles,
                        "content": content,
                    }
                )

    return chunks


def expand_long_block(page_title: str, heading: str | None, block: str) -> list[tuple[str | None, str]]:
    """Split oversized ## blocks on ### then #### so late procedures stay in the RAG index."""
    plain = strip_markdown(block)
    if len(plain) <= MAX_CHUNK_CHARS:
        return [(heading, block)]

    def split_on(marker: str, source: str, parent_label: str | None) -> list[tuple[str | None, str]]:
        parts = re.split(rf"(?m)^({re.escape(marker)}\s+.+)$", source)
        if len(parts) <= 1:
            return [(parent_label, source)]
        out: list[tuple[str | None, str]] = []
        preamble = parts[0].strip()
        if preamble:
            out.append((parent_label, preamble))
        level = marker.count("#")
        for i in range(1, len(parts), 2):
            sub_heading = re.sub(rf"^{re.escape(marker)}\s+", "", parts[i]).strip()
            sub_body = parts[i + 1] if i + 1 < len(parts) else ""
            prefix = f"# {page_title}\n\n"
            if heading:
                prefix += f"## {heading}\n\n"
            sub_block = f"{prefix}{marker} {sub_heading}\n{sub_body}"
            label = f"{parent_label} — {sub_heading}" if parent_label else sub_heading
            if len(strip_markdown(sub_block)) > MAX_CHUNK_CHARS and level < 4:
                out.extend(split_on("#" * (level + 1), sub_block, label))
            else:
                out.append((label, sub_block))
        return out

    return split_on("###", block, heading)


def main() -> None:
    chunks = build_index()
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(json.dumps(chunks, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"Wrote {len(chunks)} chunks -> {OUT.relative_to(ROOT)}")
    # summary by top-level
    from collections import Counter

    c = Counter()
    for ch in chunks:
        top = ch["path"].split("/")[2] if ch["path"].count("/") >= 2 else "root"
        c[top] += 1
    for k, v in sorted(c.items()):
        print(f"  {k}: {v}")


if __name__ == "__main__":
    main()
