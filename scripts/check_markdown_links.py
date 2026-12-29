#!/usr/bin/env python3
"""Checks that every local link and picture in the repository's Markdown pages exists."""
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parent.parent
FILES = sorted({*ROOT.glob("*.md"), *(ROOT / "docs").glob("**/*.md")})

# [text](target), ![picture](target) and the src/srcset/href of HTML in a page.
LINK_RE = re.compile(r"\]\(([^)\s]+)[^)]*\)|(?:src|srcset|href)=\"([^\"]+)\"")
IGNORE_PREFIXES = ("http://", "https://", "#", "mailto:")


def missing_links(files, root=ROOT):
    missing = []
    for file_path in files:
        text = file_path.read_text(encoding="utf-8")
        for match in LINK_RE.finditer(text):
            raw_target = match.group(1) or match.group(2)
            target = raw_target.split("#", 1)[0].strip()
            if not target or target.startswith(IGNORE_PREFIXES):
                continue
            if not (file_path.parent / target).resolve().exists():
                missing.append((file_path.relative_to(root), raw_target))
    return missing


def main():
    missing = missing_links(FILES)
    for source, target in missing:
        print(f"MISSING LINK: {source} -> {target}")
    if missing:
        return 1
    print("All checked local markdown links exist.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
