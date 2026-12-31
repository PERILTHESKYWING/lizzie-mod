#!/usr/bin/env python3
"""The files people download from this mod's GitHub page.

`.github/workflows/downloads.yml` packs the app for every kind of computer once a day and puts the
packages on one release, the one GitHub marks as "Latest". Their names never change, so README.md
links straight to `releases/latest/download/<name>`.

The packing machines do not always come: some nights GitHub has no free Mac for 15 minutes and gives
the job up. The other packages do not wait for it then. The release takes over the last file of that
kind, its text says so, and the next run of the day packs only what is still missing.

Usage:
  downloads.py plan --repo OWNER/REPO [--force]   which parts have to be packed?
  downloads.py collect FROM TO NOTES --repo OWNER/REPO --commit SHA --day YYYY-MM-DD
                                      the files of the release in TO and its text in NOTES
  downloads.py late --repo OWNER/REPO  fails when a download has been waiting for days
  downloads.py old --repo OWNER/REPO   tags of downloads that a newer one has replaced
"""
from __future__ import annotations

import argparse
from dataclasses import astuple, dataclass
import datetime
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys

TAG_PREFIX = "lizzie-"
KEEP = 2
LATE_DAYS = 3

# How the names of its packages start, and the job of downloads.yml that packs them.
PARTS = {"windows64": "windows", "mac-apple": "mac-apple", "mac-intel": "mac-intel", "linux64": "linux"}


@dataclass(frozen=True)
class Download:
    built: str  # how the name that the packaging scripts give it ends
    name: str  # the name people see
    computer: str
    who: str

    @property
    def part(self) -> str:
        return next(part for start, part in PARTS.items() if self.built.startswith(start))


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

@dataclass(frozen=True)
class Made:
    """What a file of a release was made from, and on which day."""

    commit: str
    day: str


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


def made(release: dict | None) -> dict[str, Made]:
    """The files of a release. Its text says what each was made from (see `notes`)."""
    if release is None:
        return {}
    whole = Made(release["target_commitish"], release["published_at"][:10])
    said = re.search(r"^<!-- made (\{.*\}) -->\s*$", release.get("body") or "", re.MULTILINE)
    each = json.loads(said[1]) if said else {}
    return {a["name"]: Made(*each.get(a["name"], astuple(whole))) for a in release["assets"]}


def outdated(files: dict[str, Made]) -> list[Download]:
    """The downloads that are missing or were made before the last change of the app."""
    changed: dict[str, bool] = {}
    for commit in {m.commit for m in files.values()}:
        paths = changed_since(commit)
        changed[commit] = paths is None or any(map(changes_the_app, paths))
    return [d for d in DOWNLOADS if d.name not in files or changed[files[d.name].commit]]


def parts_to_pack(files: dict[str, Made], day: str) -> list[str]:
    """What was packed today already waits for tomorrow, however often the app changes."""
    due = {d.part for d in outdated(files) if d.name not in files or files[d.name].day != day}
    return [p for p in PARTS.values() if p in due]


def waiting_since(commit: str) -> str:
    """The day of the first change on main after that commit."""
    log = ["git", "log", "--first-parent", "--reverse", "--format=%cs", f"{commit}..HEAD"]
    done = subprocess.run(log, capture_output=True, text=True)
    return next(iter(done.stdout.split()), "")


def changed_since(commit: str) -> list[str] | None:
    """The paths that differ from that commit, None when it is unknown."""
    done = subprocess.run(
        ["git", "diff", "--name-only", commit, "HEAD"], capture_output=True, text=True
    )
    return done.stdout.splitlines() if done.returncode == 0 else None


def today() -> datetime.date:
    return datetime.datetime.now(datetime.timezone.utc).date()


def plan(repo: str, force: bool) -> dict[str, str]:
    published = releases(repo)
    day = today()
    parts = list(PARTS.values()) if force else parts_to_pack(made(next(iter(published), None)), day.isoformat())
    tag, number = next_tag(day, [r["tag_name"] for r in published])
    return {
        "build": str(bool(parts)).lower(),
        "parts": json.dumps(parts),
        "macs": json.dumps([p.removeprefix("mac-") for p in parts if p.startswith("mac-")]),
        "day": day.isoformat(),
        "tag": tag,
        "number": str(number),
        # The packaging scripts and the app itself know versions of this form only.
        "version": f"next-{day.isoformat()}.{number}",
        "title": f"Download LizzieYzy ({day.day} {day:%B %Y})",
    }


def collect(source: Path, target: Path) -> list[str]:
    """Moves the new packages to the target, under their public names. Returns these names."""
    target.mkdir(parents=True, exist_ok=True)
    files = [p for p in source.rglob("*") if p.is_file()] if source.is_dir() else []
    collected = []
    for part in PARTS.values():
        found = {
            d: [p for p in files if p.name.endswith("-" + d.built)] for d in DOWNLOADS if d.part == part
        }
        if not any(found.values()):
            continue  # that machine did not come, or its packing failed
        for download, built in found.items():
            if len(built) != 1:
                raise SystemExit(f"expected one package for {download.name}, found {len(built)}")
            shutil.move(built[0], target / download.name)
            collected.append(download.name)
    return collected


def take_over(repo: str, release: dict | None, names: list[str], target: Path) -> None:
    """Fetches the files that were not packed this time from the release before."""
    missing = set(names).difference(made(release))
    if missing:
        raise SystemExit(f"there is no earlier file for {', '.join(sorted(missing))}")
    for asset in release["assets"] if release else []:
        if asset["name"] in names:
            file = ["gh", "api", f"repos/{repo}/releases/assets/{asset['id']}"]
            with open(target / asset["name"], "wb") as out:
                subprocess.run(file + ["-H", "Accept: application/octet-stream"], check=True, stdout=out)


def prepare(repo: str, source: Path, target: Path, now: Made) -> str | None:
    """Puts all files of the next release into the target. Returns its text, None without a new file."""
    new = collect(source, target)
    if not new:
        return None
    before = next(iter(releases(repo)), None)
    kept = [d.name for d in DOWNLOADS if d.name not in new]
    take_over(repo, before, kept, target)
    return notes(repo, {**made(before), **dict.fromkeys(new, now)})


def link(repo: str, download: Download) -> str:
    return f"https://github.com/{repo}/releases/latest/download/{download.name}"


def notes(repo: str, files: dict[str, Made]) -> str:
    files = {d.name: files[d.name] for d in DOWNLOADS}
    older = outdated(files)
    lines = ["**Which file do I need?**", "", "| Your computer | Click to download |", "| --- | --- |"]
    lines += [
        f"| {d.computer}: {d.who} | [{d.name}]({link(repo, d)}) |" for d in DOWNLOADS
    ]
    if older:
        lines += [
            "",
            f"Not new today: {', '.join(d.name for d in older)}. This is an earlier version and it works. "
            "To get the newest one, open the app and click **Help**, then **Update LizzieYzy (mod)**.",
        ]
    lines += [
        "",
        f"New here? The [front page](https://github.com/{repo}#readme) shows every step with pictures.",
        "",
        'You do not need the two "Source code" files.',
        "",
        # For `made`, which reads it again at the next run.
        f"<!-- made {json.dumps({name: astuple(m) for name, m in files.items()})} -->",
    ]
    return "\n".join(lines) + "\n"


def late(files: dict[str, Made], day: datetime.date) -> list[str]:
    """The downloads that should have been made anew days ago."""
    limit = (day - datetime.timedelta(days=LATE_DAYS)).isoformat()
    return [
        d.name
        for d in outdated(files)
        if d.name not in files or waiting_since(files[d.name].commit) < limit
    ]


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
    p.add_argument("notes", type=Path)
    p.add_argument("--repo", required=True)
    p.add_argument("--commit", required=True)
    p.add_argument("--day", required=True)
    p = commands.add_parser("late")
    p.add_argument("--repo", required=True)
    p = commands.add_parser("old")
    p.add_argument("--repo", required=True)
    args = parser.parse_args(argv)
    if args.command == "plan":
        emit(plan(args.repo, args.force))
    elif args.command == "collect":
        text = prepare(args.repo, args.source, args.target, Made(args.commit, args.day))
        emit({"new": str(text is not None).lower()})
        if text is not None:
            args.notes.write_text(text, encoding="utf-8")
            for path in sorted(args.target.iterdir()):
                print(f"{path.stat().st_size / 1e6:8.0f} MB  {path.name}")
    elif args.command == "late":
        waiting = late(made(next(iter(releases(args.repo)), None)), today())
        if waiting:
            raise SystemExit(f"not made anew for more than {LATE_DAYS} days: {', '.join(waiting)}")
    else:
        for release in releases(args.repo)[KEEP:]:
            print(release["tag_name"])
    return 0


if __name__ == "__main__":
    sys.exit(main())
