#!/usr/bin/env python3
"""The files people download from this mod's GitHub page.

`.github/workflows/downloads.yml` packs the app for every kind of computer once a day and puts the
packages on one release, the one GitHub marks as "Latest". Their names never change, so README.md
links straight to `releases/latest/download/<name>`.

Usage:
  downloads.py plan --repo OWNER/REPO [--force]   does the program differ from the latest download?
  downloads.py collect FROM TO                    gives the packages in FROM their public names
  downloads.py notes --repo OWNER/REPO --commit SHA   the text of the release
  downloads.py old --repo OWNER/REPO              tags of downloads that a newer one has replaced
"""
from __future__ import annotations

import argparse
from dataclasses import dataclass
import datetime
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys

TAG_PREFIX = "lizzie-"
KEEP = 2


@dataclass(frozen=True)
class Download:
    built: str  # how the name that the packaging scripts give it ends
    name: str  # the name people see
    computer: str
    who: str


DOWNLOADS = (
    Download("windows64.nvidia.portable.zip", "LizzieYzy-Windows-NVIDIA.zip", "Windows", "NVIDIA graphics card"),
    Download("windows64.opencl.portable.zip", "LizzieYzy-Windows-AMD-Intel.zip", "Windows", "AMD or Intel graphics"),
    Download("windows64.with-katago.portable.zip", "LizzieYzy-Windows-Any-PC.zip", "Windows", "any PC (slower)"),
    Download("mac-apple-silicon.with-katago.dmg", "LizzieYzy-Mac-Apple-Chip.dmg", "Mac", "Apple chip (M1 or newer)"),
    Download("mac-intel.with-katago.dmg", "LizzieYzy-Mac-Intel-Chip.dmg", "Mac", "Intel chip"),
    Download("linux64.opencl.zip", "LizzieYzy-Linux-Graphics-Card.zip", "Linux", "NVIDIA, AMD or Intel graphics"),
    Download("linux64.with-katago.zip", "LizzieYzy-Linux-Any-PC.zip", "Linux", "any PC (slower)"),
    # The one package that does not bring everything it needs.
    Download("linux64.nvidia.zip", "LizzieYzy-Linux-CUDA.zip", "Linux", "NVIDIA, with CUDA 12 and cuDNN 9 installed"),
)

# Changes to these alone do not change the app, so they need no new packages.
NOT_THE_APP = ("docs/", "mobile/", "changelog.d/", ".github/", "src/test/", "scripts/test_")


def changes_the_app(path: str) -> bool:
    return not (path.endswith(".md") or path.startswith(NOT_THE_APP))


def gh_json(*args: str):
    out = subprocess.run(["gh", "api", *args], check=True, capture_output=True, text=True).stdout
    return json.loads(out)


def releases(repo: str) -> list[dict]:
    """The published downloads, the newest first."""
    found = [
        r
        for r in gh_json(f"repos/{repo}/releases?per_page=100")
        if r["tag_name"].startswith(TAG_PREFIX) and not r["draft"]
    ]
    return sorted(found, key=lambda r: r["published_at"], reverse=True)


def next_tag(day: datetime.date, taken: list[str]) -> tuple[str, int]:
    """The tag of today's next release and its number of the day (1 to 99)."""
    for number in range(1, 100):
        tag = f"{TAG_PREFIX}{day.isoformat()}" + ("" if number == 1 else f".{number}")
        if tag not in taken:
            return tag, number
    raise SystemExit("99 downloads were made today already")


def needs_build(latest: dict | None, changed: list[str] | None) -> bool:
    """changed: paths that differ from the latest download's commit, None when that is unknown."""
    if latest is None or changed is None:
        return True
    names = {a["name"] for a in latest["assets"]}
    return not names.issuperset(d.name for d in DOWNLOADS) or any(map(changes_the_app, changed))


def changed_since(commit: str) -> list[str] | None:
    done = subprocess.run(
        ["git", "diff", "--name-only", commit, "HEAD"], capture_output=True, text=True
    )
    return done.stdout.splitlines() if done.returncode == 0 else None


def plan(repo: str, force: bool) -> dict[str, str]:
    published = releases(repo)
    latest = published[0] if published else None
    build = force or needs_build(latest, changed_since(latest["target_commitish"]) if latest else None)
    day = datetime.datetime.now(datetime.timezone.utc).date()
    tag, number = next_tag(day, [r["tag_name"] for r in published])
    return {
        "build": str(build).lower(),
        "day": day.isoformat(),
        "tag": tag,
        "number": str(number),
        # The packaging scripts and the app itself know versions of this form only.
        "version": f"next-{day.isoformat()}.{number}",
        "title": f"Download LizzieYzy ({day.day} {day:%B %Y})",
    }


def collect(source: Path, target: Path) -> list[Path]:
    target.mkdir(parents=True, exist_ok=True)
    files = [p for p in source.rglob("*") if p.is_file()]
    collected = []
    for download in DOWNLOADS:
        built = [p for p in files if p.name.endswith("-" + download.built)]
        if len(built) != 1:
            raise SystemExit(f"expected one package for {download.name}, found {len(built)}")
        collected.append(Path(shutil.move(built[0], target / download.name)))
    return collected


def link(repo: str, download: Download) -> str:
    return f"https://github.com/{repo}/releases/latest/download/{download.name}"


def notes(repo: str, commit: str) -> str:
    lines = ["**Which file do I need?**", "", "| Your computer | Click to download |", "| --- | --- |"]
    lines += [
        f"| {d.computer}: {d.who} | [{d.name}]({link(repo, d)}) |" for d in DOWNLOADS
    ]
    lines += [
        "",
        f"New here? The [front page](https://github.com/{repo}#readme) shows every step with pictures.",
        "",
        'You do not need the two "Source code" files.',
        "",
        f"<sub>Made from {commit}.</sub>",
    ]
    return "\n".join(lines) + "\n"


def emit(values: dict[str, str]) -> None:
    text = "".join(f"{k}={v}\n" for k, v in values.items())
    print(text, end="")
    if os.environ.get("GITHUB_OUTPUT"):
        with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as f:
            f.write(text)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    commands = parser.add_subparsers(dest="command", required=True)
    p = commands.add_parser("plan")
    p.add_argument("--repo", required=True)
    p.add_argument("--force", action="store_true")
    p = commands.add_parser("collect")
    p.add_argument("source", type=Path)
    p.add_argument("target", type=Path)
    p = commands.add_parser("notes")
    p.add_argument("--repo", required=True)
    p.add_argument("--commit", required=True)
    p = commands.add_parser("old")
    p.add_argument("--repo", required=True)
    args = parser.parse_args(argv)
    if args.command == "plan":
        emit(plan(args.repo, args.force))
    elif args.command == "collect":
        for path in collect(args.source, args.target):
            print(f"{path.stat().st_size / 1e6:8.0f} MB  {path.name}")
    elif args.command == "notes":
        print(notes(args.repo, args.commit), end="")
    else:
        for release in releases(args.repo)[KEEP:]:
            print(release["tag_name"])
    return 0


if __name__ == "__main__":
    sys.exit(main())
