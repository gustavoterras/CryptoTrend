#!/usr/bin/env python3
"""
CryptoTrend LLM-Agnostic Markdown RAG Indexer, Validator, and CLI Search Tool.

Pure Python 3 standard library (zero third-party dependencies).
Development-only tool — never bundled into the Android APK.

Usage:
    python3 docs/rag/tools/indexer.py build
    python3 docs/rag/tools/indexer.py validate
    python3 docs/rag/tools/indexer.py search "query terms" [--kind rule] [--domain dsm] [--module :core:dsm] [--top 5]
"""

from __future__ import annotations

import argparse
import hashlib
import json
import math
import re
import sys
from collections import Counter
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any

RAG_ROOT = Path(__file__).resolve().parent.parent
REPO_ROOT = RAG_ROOT.parent.parent
INDEX_MD_PATH = RAG_ROOT / "INDEX.md"
INDEX_JSON_PATH = RAG_ROOT / "index.json"
SETTINGS_GRADLE_PATH = REPO_ROOT / "settings.gradle.kts"

DOC_FOLDERS = ("rules", "knowledge", "workflows", "checklists")
VALID_KINDS = {"rule", "knowledge", "workflow", "checklist"}
VALID_DOMAINS = {
    "architecture",
    "dsm",
    "market",
    "charts",
    "onchain",
    "portfolio",
    "alerts",
    "simbot",
    "widgets",
    "ai_internals",
    "quality",
}
REQUIRED_FIELDS = (
    "id",
    "title",
    "kind",
    "domain",
    "modules",
    "keywords",
    "triggers",
    "summary",
    "last_verified",
    "source_of_truth",
    "related_ids",
)
KIND_ORDER = {"rule": 0, "knowledge": 1, "workflow": 2, "checklist": 3}
KIND_TITLES = {
    "rule": "Mandatory Rules (`rules/`)",
    "knowledge": "System & Domain Knowledge (`knowledge/`)",
    "workflow": "Operational Workflows (`workflows/`)",
    "checklist": "Verification Checklists (`checklists/`)",
}
STOPWORDS = {
    "a", "an", "and", "are", "as", "at", "be", "by", "for", "from", "has",
    "in", "is", "it", "of", "on", "or", "that", "the", "to", "use", "with",
}


@dataclass
class SectionChunk:
    heading: str
    anchor: str
    level: int
    start_line: int
    end_line: int
    char_count: int
    text: str = ""


@dataclass
class RagDocument:
    rel_path: str  # relative to docs/rag/
    repo_rel_path: str  # relative to repo root
    abs_path: Path
    meta: dict[str, Any]
    body: str
    body_start_line: int
    sections: list[SectionChunk] = field(default_factory=list)
    content_hash: str = ""
    raw_links: list[str] = field(default_factory=list)


def slugify_heading(heading: str) -> str:
    slug = heading.strip().lower()
    slug = re.sub(r"[`*_~]", "", slug)
    slug = re.sub(r"[^\w\s-]", "", slug)
    slug = re.sub(r"\s+", "-", slug)
    slug = re.sub(r"-{2,}", "-", slug)
    return slug.strip("-")


def strip_quotes(value: str) -> str:
    v = value.strip()
    if len(v) >= 2 and ((v[0] == '"' and v[-1] == '"') or (v[0] == "'" and v[-1] == "'")):
        return v[1:-1]
    return v


def parse_inline_list(raw: str) -> list[str]:
    inner = raw.strip()[1:-1].strip()
    if not inner:
        return []
    # Try strict JSON first (fast path for ["a", "b"])
    try:
        parsed = json.loads(raw.strip())
        if isinstance(parsed, list):
            return [str(x).strip() for x in parsed if str(x).strip()]
    except json.JSONDecodeError:
        pass

    # Fallback parser supporting unquoted bare words and quoted items with commas inside quotes
    items: list[str] = []
    current: list[str] = []
    quote_char: str | None = None
    escaped = False
    for ch in inner:
        if escaped:
            current.append(ch)
            escaped = False
            continue
        if ch == "\\" and quote_char is not None:
            escaped = True
            continue
        if quote_char is not None:
            if ch == quote_char:
                quote_char = None
            else:
                current.append(ch)
        else:
            if ch in ('"', "'"):
                quote_char = ch
            elif ch == ",":
                token = "".join(current).strip()
                if token:
                    items.append(strip_quotes(token))
                current = []
            else:
                current.append(ch)
    tail = "".join(current).strip()
    if tail:
        items.append(strip_quotes(tail))
    return items


def parse_frontmatter(raw_text: str, file_label: str) -> tuple[dict[str, Any], str, int]:
    lines = raw_text.splitlines()
    if not lines or lines[0].strip() != "---":
        raise ValueError(f"{file_label}: missing opening '---' YAML frontmatter delimiter")

    end_idx = None
    for i in range(1, len(lines)):
        if lines[i].strip() == "---":
            end_idx = i
            break
    if end_idx is None:
        raise ValueError(f"{file_label}: missing closing '---' YAML frontmatter delimiter")

    meta: dict[str, Any] = {}
    current_list_key: str | None = None
    for line_no, raw_line in enumerate(lines[1:end_idx], start=2):
        stripped = raw_line.strip()
        if not stripped or stripped.startswith("#"):
            continue
        if stripped.startswith("- ") and current_list_key is not None:
            meta[current_list_key].append(strip_quotes(stripped[2:].strip()))
            continue
        if ":" not in raw_line:
            raise ValueError(f"{file_label}:{line_no}: invalid frontmatter line: {raw_line!r}")
        key, val = raw_line.split(":", 1)
        key = key.strip()
        val = val.strip()
        if not val:
            meta[key] = []
            current_list_key = key
        elif val.startswith("[") and val.endswith("]"):
            meta[key] = parse_inline_list(val)
            current_list_key = None
        else:
            meta[key] = strip_quotes(val)
            current_list_key = None

    body = "\n".join(lines[end_idx + 1 :]).lstrip("\n")
    body_start_line = end_idx + 2
    return meta, body, body_start_line


def extract_sections(body: str, body_start_line: int) -> list[SectionChunk]:
    lines = body.splitlines()
    headings: list[tuple[int, int, str]] = []  # (line_offset, level, title)
    in_code_fence = False
    for idx, line in enumerate(lines):
        if line.strip().startswith("```"):
            in_code_fence = not in_code_fence
            continue
        if in_code_fence:
            continue
        m = re.match(r"^(#{2,3})\s+(.+?)\s*$", line)
        if m:
            headings.append((idx, len(m.group(1)), m.group(2).strip()))

    sections: list[SectionChunk] = []
    for i, (offset, level, heading) in enumerate(headings):
        next_offset = headings[i + 1][0] if i + 1 < len(headings) else len(lines)
        chunk_text = "\n".join(lines[offset:next_offset]).strip()
        sections.append(
            SectionChunk(
                heading=heading,
                anchor=slugify_heading(heading),
                level=level,
                start_line=body_start_line + offset,
                end_line=body_start_line + max(offset, next_offset - 1),
                char_count=len(chunk_text),
                text=chunk_text,
            )
        )
    return sections


def extract_markdown_links(body: str) -> list[str]:
    # Strip fenced code blocks first so examples inside code fences aren't treated as links
    cleaned = re.sub(r"```[\s\S]*?```", "", body)
    links: list[str] = []
    for match in re.finditer(r"(?<!!)\[[^\]]+\]\(([^)\s]+)(?:\s+\"[^\"]*\")?\)", cleaned):
        links.append(match.group(1).strip())
    return links


def load_gradle_modules() -> set[str]:
    if not SETTINGS_GRADLE_PATH.exists():
        return set()
    content = SETTINGS_GRADLE_PATH.read_text(encoding="utf-8")
    return set(re.findall(r'include\(\s*"([^"]+)"\s*\)', content))


def discover_documents() -> tuple[list[RagDocument], list[str]]:
    docs: list[RagDocument] = []
    errors: list[str] = []
    for folder in DOC_FOLDERS:
        folder_path = RAG_ROOT / folder
        if not folder_path.exists():
            errors.append(f"Missing required RAG folder: docs/rag/{folder}")
            continue
        for md_path in sorted(folder_path.glob("*.md")):
            rel_path = md_path.relative_to(RAG_ROOT).as_posix()
            repo_rel_path = md_path.relative_to(REPO_ROOT).as_posix()
            raw_text = md_path.read_text(encoding="utf-8")
            try:
                meta, body, body_start_line = parse_frontmatter(raw_text, repo_rel_path)
            except ValueError as exc:
                errors.append(str(exc))
                continue
            sections = extract_sections(body, body_start_line)
            links = extract_markdown_links(body)
            content_hash = hashlib.sha256(raw_text.encode("utf-8")).hexdigest()[:16]
            docs.append(
                RagDocument(
                    rel_path=rel_path,
                    repo_rel_path=repo_rel_path,
                    abs_path=md_path,
                    meta=meta,
                    body=body,
                    body_start_line=body_start_line,
                    sections=sections,
                    content_hash=content_hash,
                    raw_links=links,
                )
            )
    docs.sort(key=lambda d: (KIND_ORDER.get(str(d.meta.get("kind", "")), 99), d.rel_path))
    return docs, errors


def validate_documents(docs: list[RagDocument], parse_errors: list[str]) -> list[str]:
    errors = list(parse_errors)
    gradle_modules = load_gradle_modules()
    seen_ids: dict[str, str] = {}
    doc_ids = {str(d.meta.get("id", "")) for d in docs if d.meta.get("id")}

    expected_folder_for_kind = {
        "rule": "rules",
        "knowledge": "knowledge",
        "workflow": "workflows",
        "checklist": "checklists",
    }

    for doc in docs:
        meta = doc.meta
        prefix = doc.repo_rel_path

        # 1. Required fields
        for req in REQUIRED_FIELDS:
            if req not in meta or meta[req] in ("", None):
                errors.append(f"{prefix}: missing required frontmatter field '{req}'")
            elif req in ("modules", "keywords", "triggers", "source_of_truth") and (
                not isinstance(meta[req], list) or len(meta[req]) == 0
            ):
                errors.append(f"{prefix}: field '{req}' must be a non-empty list")
            elif req == "related_ids" and not isinstance(meta[req], list):
                errors.append(f"{prefix}: field 'related_ids' must be a list")

        # 2. Unique ID
        doc_id = str(meta.get("id", ""))
        if doc_id:
            if doc_id in seen_ids:
                errors.append(f"{prefix}: duplicate id '{doc_id}' (already used in {seen_ids[doc_id]})")
            else:
                seen_ids[doc_id] = prefix

        # 3. Valid kind & folder match
        kind = str(meta.get("kind", ""))
        if kind not in VALID_KINDS:
            errors.append(f"{prefix}: invalid kind '{kind}' (expected one of {sorted(VALID_KINDS)})")
        else:
            folder = doc.rel_path.split("/", 1)[0]
            if folder != expected_folder_for_kind[kind]:
                errors.append(
                    f"{prefix}: kind '{kind}' should live under '{expected_folder_for_kind[kind]}/', not '{folder}/'"
                )

        # 4. Valid domain
        domain = str(meta.get("domain", ""))
        if domain not in VALID_DOMAINS:
            errors.append(f"{prefix}: invalid domain '{domain}' (expected one of {sorted(VALID_DOMAINS)})")

        # 5. Date format
        last_verified = str(meta.get("last_verified", ""))
        if last_verified and not re.match(r"^\d{4}-\d{2}-\d{2}$", last_verified):
            errors.append(f"{prefix}: last_verified '{last_verified}' must match YYYY-MM-DD")

        # 6. Modules exist in settings.gradle.kts
        if gradle_modules and isinstance(meta.get("modules"), list):
            for mod in meta["modules"]:
                if mod not in gradle_modules:
                    errors.append(f"{prefix}: unknown Gradle module '{mod}' (not found in settings.gradle.kts)")

        # 7. source_of_truth paths exist in repo
        if isinstance(meta.get("source_of_truth"), list):
            for sot in meta["source_of_truth"]:
                target = REPO_ROOT / sot
                if not target.exists():
                    errors.append(f"{prefix}: source_of_truth path does not exist: '{sot}'")

        # 8. related_ids exist
        if isinstance(meta.get("related_ids"), list):
            for rel_id in meta["related_ids"]:
                if rel_id not in doc_ids:
                    errors.append(f"{prefix}: related_id '{rel_id}' does not match any document id")

        # 9. Relative markdown links resolve to real files
        for link in doc.raw_links:
            if link.startswith(("http://", "https://", "mailto:", "#")):
                continue
            path_part = link.split("#", 1)[0]
            if not path_part:
                continue
            resolved = (doc.abs_path.parent / path_part).resolve()
            if not resolved.exists():
                errors.append(f"{prefix}: broken relative link '{link}'")

    # 10. Verify generated files are fresh if validate runs standalone (non-fatal notice only if missing)
    return errors


def build_index_json_payload(docs: list[RagDocument]) -> dict[str, Any]:
    entries = []
    for doc in docs:
        meta = doc.meta
        entries.append(
            {
                "id": meta["id"],
                "title": meta["title"],
                "kind": meta["kind"],
                "domain": meta["domain"],
                "path": doc.repo_rel_path,
                "rel_path": doc.rel_path,
                "modules": meta["modules"],
                "scope_paths": meta.get("scope_paths", []),
                "keywords": meta["keywords"],
                "triggers": meta["triggers"],
                "summary": meta["summary"],
                "last_verified": meta["last_verified"],
                "source_of_truth": meta["source_of_truth"],
                "related_ids": meta["related_ids"],
                "content_hash": doc.content_hash,
                "sections": [
                    {
                        "heading": s.heading,
                        "anchor": s.anchor,
                        "level": s.level,
                        "start_line": s.start_line,
                        "end_line": s.end_line,
                        "char_count": s.char_count,
                    }
                    for s in doc.sections
                ],
            }
        )

    counts = Counter(e["kind"] for e in entries)
    return {
        "schema_version": "1.0",
        "project": "CryptoTrend",
        "language": "en",
        "audience": "development-ai-agnostic",
        "doc_count": len(entries),
        "counts_by_kind": {k: counts.get(k, 0) for k in ("rule", "knowledge", "workflow", "checklist")},
        "documents": entries,
    }


def render_index_md(docs: list[RagDocument]) -> str:
    counts = Counter(str(d.meta["kind"]) for d in docs)
    lines: list[str] = [
        "# CryptoTrend Development Knowledge Hub (`INDEX.md`)",
        "",
        "> **Auto-generated** by `docs/rag/tools/indexer.py build`. Do not edit manually.",
        "> **Scope:** 100% LLM-agnostic, English-only development knowledge base for AI coding assistants (not bundled into the Android APK and not used by the app's runtime AI).",
        "",
        f"- **Indexed documents:** {len(docs)} (`rules`: {counts.get('rule', 0)}, `knowledge`: {counts.get('knowledge', 0)}, `workflows`: {counts.get('workflow', 0)}, `checklists`: {counts.get('checklist', 0)})",
        "- **Machine-readable index:** `docs/rag/index.json`",
        "- **Living SimBot history log:** `docs/simbot-calibration-log.md`",
        "",
        "## Quick Retrieval Protocol (Any AI / CLI)",
        "",
        "1. Read this routing table first to pick the 1–3 relevant files for your task.",
        "2. Or run ranked keyword search before opening files:",
        "   ```bash",
        '   python3 docs/rag/tools/indexer.py search "<topic or symbol>"',
        '   python3 docs/rag/tools/indexer.py search "<topic>" --kind rule --domain dsm',
        "   ```",
        "3. After changing rules, modules, or docs in `docs/rag/`, rebuild and validate:",
        "   ```bash",
        "   python3 docs/rag/tools/indexer.py build && python3 docs/rag/tools/indexer.py validate",
        "   ```",
        "",
    ]

    for kind in ("rule", "knowledge", "workflow", "checklist"):
        group = [d for d in docs if d.meta.get("kind") == kind]
        if not group:
            continue
        lines.append(f"## {KIND_TITLES[kind]}")
        lines.append("")
        lines.append("| ID | Document | Domain | Modules | When to Read (Triggers) | Summary |")
        lines.append("| :--- | :--- | :--- | :--- | :--- | :--- |")
        for doc in group:
            m = doc.meta
            doc_link = f"[{m['title']}](./{doc.rel_path})"
            mods = ", ".join(f"`{x}`" for x in m["modules"][:4])
            if len(m["modules"]) > 4:
                mods += f" (+{len(m['modules']) - 4})"
            triggers = "; ".join(m["triggers"][:2])
            summary = str(m["summary"]).replace("|", "\\|")
            triggers = triggers.replace("|", "\\|")
            lines.append(
                f"| `{m['id']}` | {doc_link} | `{m['domain']}` | {mods} | {triggers} | {summary} |"
            )
        lines.append("")

    return "\n".join(lines).rstrip() + "\n"


def tokenize(text: str) -> list[str]:
    tokens = re.findall(r"[a-z0-9:_-]+", text.lower())
    out: list[str] = []
    for tok in tokens:
        if len(tok) <= 1 or tok in STOPWORDS:
            continue
        out.append(tok)
        # Also split snake/kebab/colon compounds into sub-tokens for flexible recall
        if any(sep in tok for sep in ("-", "_", ":")):
            for sub in re.split(r"[-_:]", tok):
                if len(sub) > 1 and sub not in STOPWORDS and sub != tok:
                    out.append(sub)
    return out


def search_documents(
    docs: list[RagDocument],
    query: str,
    kind_filter: str | None = None,
    domain_filter: str | None = None,
    module_filter: str | None = None,
    top_n: int = 5,
) -> list[dict[str, Any]]:
    filtered = []
    for d in docs:
        if kind_filter and d.meta.get("kind") != kind_filter:
            continue
        if domain_filter and d.meta.get("domain") != domain_filter:
            continue
        if module_filter and module_filter not in d.meta.get("modules", []):
            continue
        filtered.append(d)

    query_tokens = tokenize(query)
    if not query_tokens:
        return []
    unique_query_tokens = list(dict.fromkeys(query_tokens))

    # Compute document frequency across corpus for IDF weighting
    doc_freq: Counter[str] = Counter()
    corpus_tokens: dict[str, set[str]] = {}
    for d in filtered:
        bag = set(
            tokenize(
                " ".join(
                    [
                        str(d.meta.get("id", "")),
                        str(d.meta.get("title", "")),
                        str(d.meta.get("domain", "")),
                        " ".join(d.meta.get("modules", [])),
                        " ".join(d.meta.get("keywords", [])),
                        " ".join(d.meta.get("triggers", [])),
                        str(d.meta.get("summary", "")),
                        d.body,
                    ]
                )
            )
        )
        corpus_tokens[d.meta["id"]] = bag
        for tok in unique_query_tokens:
            if tok in bag or any(t.startswith(tok) for t in bag if len(tok) >= 3):
                doc_freq[tok] += 1

    total_docs = max(len(filtered), 1)
    scored: list[dict[str, Any]] = []

    for d in filtered:
        m = d.meta
        field_bags = {
            "id": (tokenize(str(m.get("id", ""))), 5.0),
            "title": (tokenize(str(m.get("title", ""))), 4.5),
            "keywords": (tokenize(" ".join(m.get("keywords", []))), 4.0),
            "triggers": (tokenize(" ".join(m.get("triggers", []))), 3.5),
            "summary": (tokenize(str(m.get("summary", ""))), 3.0),
            "modules": (tokenize(" ".join(m.get("modules", []))), 2.5),
            "body": (tokenize(d.body), 1.0),
        }

        score = 0.0
        matched_terms: set[str] = set()
        for qtok in unique_query_tokens:
            df = doc_freq.get(qtok, 0)
            idf = math.log((total_docs + 1.0) / (df + 0.5)) + 1.0
            term_hit = False
            for fname, (tokens, weight) in field_bags.items():
                exact_count = tokens.count(qtok)
                if exact_count > 0:
                    tf = 1.0 + math.log(exact_count)
                    score += weight * idf * tf
                    term_hit = True
                elif len(qtok) >= 4:
                    prefix_hits = sum(1 for t in tokens if t.startswith(qtok) or qtok in t)
                    if prefix_hits > 0:
                        score += weight * idf * 0.55
                        term_hit = True
            if term_hit:
                matched_terms.add(qtok)

        if score <= 0:
            continue

        # Coverage bonus when a document matches a high fraction of distinct query terms
        coverage = len(matched_terms) / len(unique_query_tokens)
        score *= 1.0 + 0.65 * coverage

        # Small boost for rules when query explicitly asks about a rule/invariant
        if m.get("kind") == "rule" and any(w in query.lower() for w in ("rule", "rules", "mandatory", "must", "overlay", "insets")):
            score *= 1.2

        # Small boost for workflows when query asks about analysis/process/report
        if m.get("kind") == "workflow" and any(w in query.lower() for w in ("workflow", "analyze", "analysis", "report", "how to", "step")):
            score *= 1.2

        # Find best matching section(s)
        best_sections: list[tuple[float, SectionChunk]] = []
        for sec in d.sections:
            sec_tokens = tokenize(sec.heading + " " + sec.text)
            sec_score = 0.0
            for qtok in unique_query_tokens:
                if qtok in tokenize(sec.heading):
                    sec_score += 3.0
                elif qtok in sec_tokens:
                    sec_score += 1.0
            if sec_score > 0:
                best_sections.append((sec_score, sec))
        best_sections.sort(key=lambda pair: pair[0], reverse=True)

        scored.append(
            {
                "id": m["id"],
                "title": m["title"],
                "kind": m["kind"],
                "domain": m["domain"],
                "path": d.repo_rel_path,
                "score": round(score, 2),
                "matched_terms": sorted(matched_terms),
                "summary": m["summary"],
                "top_sections": [
                    f"#{sec.anchor} ({sec.heading}, L{sec.start_line}-L{sec.end_line})"
                    for _, sec in best_sections[:2]
                ],
            }
        )

    scored.sort(key=lambda item: (-item["score"], KIND_ORDER.get(item["kind"], 99), item["id"]))
    return scored[:top_n]


def cmd_build() -> int:
    docs, parse_errors = discover_documents()
    errors = validate_documents(docs, parse_errors)
    if errors:
        print(f"BUILD ABORTED — {len(errors)} validation error(s):", file=sys.stderr)
        for err in errors:
            print(f"  - {err}", file=sys.stderr)
        return 1

    index_md = render_index_md(docs)
    index_json = build_index_json_payload(docs)

    INDEX_MD_PATH.write_text(index_md, encoding="utf-8")
    INDEX_JSON_PATH.write_text(json.dumps(index_json, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    print(
        f"OK: Indexed {len(docs)} documents -> "
        f"{INDEX_MD_PATH.relative_to(REPO_ROOT).as_posix()} and "
        f"{INDEX_JSON_PATH.relative_to(REPO_ROOT).as_posix()}"
    )
    return 0


def cmd_validate() -> int:
    docs, parse_errors = discover_documents()
    errors = validate_documents(docs, parse_errors)

    # Also verify generated index files exist and match current doc count/hashes
    if not INDEX_MD_PATH.exists():
        errors.append("Generated file missing: docs/rag/INDEX.md (run 'indexer.py build')")
    if not INDEX_JSON_PATH.exists():
        errors.append("Generated file missing: docs/rag/index.json (run 'indexer.py build')")
    elif not errors:
        try:
            saved = json.loads(INDEX_JSON_PATH.read_text(encoding="utf-8"))
            saved_hashes = {d["id"]: d.get("content_hash") for d in saved.get("documents", [])}
            current_hashes = {d.meta["id"]: d.content_hash for d in docs}
            if saved_hashes != current_hashes:
                errors.append("docs/rag/index.json is stale (run 'python3 docs/rag/tools/indexer.py build')")
        except (json.JSONDecodeError, KeyError) as exc:
            errors.append(f"docs/rag/index.json is corrupted: {exc}")

    if errors:
        print(f"VALIDATION FAILED — {len(errors)} error(s):", file=sys.stderr)
        for err in errors:
            print(f"  - {err}", file=sys.stderr)
        return 1

    print(f"VALIDATION PASSED — {len(docs)} documents verified, 0 errors.")
    return 0


def cmd_search(args: argparse.Namespace) -> int:
    docs, parse_errors = discover_documents()
    if parse_errors:
        for err in parse_errors:
            print(f"WARN: {err}", file=sys.stderr)

    results = search_documents(
        docs,
        query=args.query,
        kind_filter=args.kind,
        domain_filter=args.domain,
        module_filter=args.module,
        top_n=args.top,
    )
    if args.json:
        print(json.dumps(results, indent=2, ensure_ascii=False))
        return 0

    if not results:
        print(f'No matches for query: "{args.query}"')
        return 0

    print(f'Top {len(results)} result(s) for "{args.query}":')
    for rank, item in enumerate(results, start=1):
        print(f"{rank}. [{item['kind']}|{item['domain']}] {item['id']} (score={item['score']}) -> {item['path']}")
        print(f"   Title:   {item['title']}")
        print(f"   Summary: {item['summary']}")
        if item["top_sections"]:
            print(f"   Chunks:  {'; '.join(item['top_sections'])}")
    return 0


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        description="CryptoTrend LLM-Agnostic Markdown RAG Indexer & Search Tool"
    )
    sub = parser.add_subparsers(dest="command", required=True)

    sub.add_parser("build", help="Validate all docs and generate docs/rag/INDEX.md + docs/rag/index.json")
    sub.add_parser("validate", help="Validate frontmatter, modules, links, related_ids, and index freshness")

    p_search = sub.add_parser("search", help="Search the knowledge hub with weighted keyword ranking")
    p_search.add_argument("query", help="Search query in English")
    p_search.add_argument("--kind", choices=sorted(VALID_KINDS), default=None, help="Filter by document kind")
    p_search.add_argument("--domain", choices=sorted(VALID_DOMAINS), default=None, help="Filter by domain")
    p_search.add_argument("--module", default=None, help="Filter by Gradle module (e.g. :core:dsm)")
    p_search.add_argument("--top", type=int, default=5, help="Max results to display (default: 5)")
    p_search.add_argument("--json", action="store_true", help="Output raw JSON")

    args = parser.parse_args(argv)
    if args.command == "build":
        return cmd_build()
    if args.command == "validate":
        return cmd_validate()
    if args.command == "search":
        return cmd_search(args)
    return 1


if __name__ == "__main__":
    raise SystemExit(main())
