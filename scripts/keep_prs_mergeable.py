#!/usr/bin/env python3
"""Keep this mod's open pull requests mergeable with main.

Used by .github/workflows/keep-prs-mergeable.yml after every push to main and on a schedule.

Most conflicts between the mod's PRs came from three shared files that almost every PR touched:
CHANGELOG.md (a new line at the top of "Unreleased"), scripts/architecture_budget.json (each PR
lowered the numbers it improved) and the feature list in docs/MOD_NOTES.md. So:

``tidy-main`` (run on main):
  * folds the entries PRs leave in ``changelog.d/*.md`` into CHANGELOG.md under "## Unreleased"
    (newest first) and deletes the fragment files;
  * tightens scripts/architecture_budget.json to the code on main.
  PR branches then never need to edit either file.

``update-prs``: for every open PR from this repository into main that main has moved past:
  * merges main into the branch: always for PRs that are ready for review, and for drafts only
    when they conflict (drafts are still being worked on);
  * resolves conflicts in files where both sides only add lines (CHANGELOG.md, changelog.d,
    docs/MOD_NOTES.md, CLAUDE.md, translation bundles) by keeping both sides, and keeps main's
    budget numbers unless the branch raised one;
  * pushes the merge, starts CI on the branch (pushes made with the workflow token start no
    workflows) and removes the merge-conflict label;
  * anything it cannot resolve: labels the PR merge-conflict and comments once with the files.

Usage:
  python3 scripts/keep_prs_mergeable.py tidy-main
  python3 scripts/keep_prs_mergeable.py update-prs --repo OWNER/NAME [--pr N] [--dry-run]
"""
from __future__ import annotations

import argparse
import json
import os
import re
import subprocess
import sys
from dataclasses import dataclass, field
from pathlib import Path

sys.dont_write_bytecode = True  # the tidy commit must only hold the changelog and budget files
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import sync_upstream  # noqa: E402

BUDGET = "scripts/architecture_budget.json"
CHANGELOG = "CHANGELOG.md"
FRAGMENTS = "changelog.d"
FRAGMENT_README = "README.md"
UNRELEASED = "## Unreleased"
LABEL = "merge-conflict"
MARKER = "<!-- keep-prs-mergeable -->"
CI_WORKFLOW = "ci.yml"


def git(*args: str, check: bool = True) -> subprocess.CompletedProcess:
    return subprocess.run(["git", *args], check=check, capture_output=True, text=True)


# ---------------------------------------------------------------------------------------------
# Changelog fragments


def fragment_paths(root: Path) -> list[Path]:
    folder = root / FRAGMENTS
    if not folder.is_dir():
        return []
    return [p for p in folder.glob("*.md") if p.name != FRAGMENT_README]


def added_at(path: Path, root: Path) -> int:
    """Commit time of the commit that added the file (0 when git does not know it)."""
    out = subprocess.run(
        ["git", "log", "--diff-filter=A", "--format=%ct", "-1", "--", str(path.relative_to(root))],
        cwd=root,
        capture_output=True,
        text=True,
    ).stdout.strip()
    return int(out) if out.isdigit() else 0


def fold_entries(changelog: str, entries: list[str]) -> str:
    """CHANGELOG text with the entries (first = top) at the start of "## Unreleased"."""
    if not entries:
        return changelog
    block = "".join(e.strip("\n") + "\n" for e in entries)
    lines = changelog.splitlines(True)
    heading = next((i for i, l in enumerate(lines) if l.rstrip() == UNRELEASED), None)
    if heading is None:
        # A release renamed "Unreleased": start a new one above the first version heading.
        first = next((i for i, l in enumerate(lines) if l.startswith("## ")), len(lines))
        lines[first:first] = [UNRELEASED + "\n", "\n", block, "\n"]
        return "".join(lines)
    at = heading + 1
    while at < len(lines) and not lines[at].strip():
        at += 1
    lines[heading + 1 : at] = ["\n", block]
    return "".join(lines)


def fold_changelog(root: Path) -> list[str]:
    """Moves changelog.d entries into CHANGELOG.md; returns the folded fragment paths."""
    paths = fragment_paths(root)
    if not paths:
        return []
    # Newest first, like hand-written entries: later merges go above earlier ones.
    paths.sort(key=lambda p: (added_at(p, root), p.name), reverse=True)
    entries = [p.read_text(encoding="utf-8") for p in paths]
    entries = [e for e in entries if e.strip()]
    changelog = root / CHANGELOG
    text = changelog.read_text(encoding="utf-8")
    changelog.write_text(fold_entries(text, entries), encoding="utf-8", newline="")
    for p in paths:
        p.unlink()
    return [str(p.relative_to(root)) for p in paths]


def tidy_main(root: Path) -> bool:
    """Folds changelog fragments and tightens budgets; commits when anything changed."""
    folded = fold_changelog(root)
    subprocess.run(
        [sys.executable, str(root / "scripts" / "check_architecture_budget.py"), "--tighten"],
        cwd=root,
        check=False,
    )
    if not git("status", "--porcelain", "--", CHANGELOG, FRAGMENTS, BUDGET).stdout.strip():
        print("main is tidy")
        return False
    git("add", "-A", "--", CHANGELOG, BUDGET)
    git("add", "-A", "--", FRAGMENTS, check=False)  # absent when no fragment was ever added
    parts = []
    if folded:
        parts.append(f"fold {len(folded)} changelog entr{'y' if len(folded) == 1 else 'ies'}")
    if git("diff", "--cached", "--quiet", "--", BUDGET, check=False).returncode:
        parts.append("tighten architecture budgets")
    message = "chore: " + " and ".join(parts or ["tidy main"]) + " after merge"
    git("commit", "-q", "-m", message)
    print(message)
    return True


# ---------------------------------------------------------------------------------------------
# Merging main into a PR branch


def auto_resolvable(path: str) -> bool:
    return (
        sync_upstream.auto_resolvable(path)
        or path == "docs/MOD_NOTES.md"
        or (path.startswith(FRAGMENTS + "/") and path.endswith(".md"))
    )


def floor_budgets(branch, main):
    """Branch budgets never below main's: PRs do not tighten (main is tightened after each merge,
    and a PR's lower number fails other PRs once merged), but a deliberate raise is kept."""
    if isinstance(branch, dict) and isinstance(main, dict):
        return {k: floor_budgets(v, main[k]) if k in main else v for k, v in branch.items()}
    if type(branch) is int and type(main) is int:
        return max(branch, main)
    return branch


def apply_budget_floor(main_ref: str) -> bool:
    """Rewrites the checked-out budget file so no number is below main's; True if it changed."""
    shown = git("show", f"{main_ref}:{BUDGET}", check=False)
    if shown.returncode != 0 or not os.path.exists(BUDGET):
        return False
    with open(BUDGET, encoding="utf-8") as f:
        text = f.read()
    try:
        branch, main = json.loads(text), json.loads(shown.stdout)
    except ValueError:
        return False
    floored = floor_budgets(branch, main)
    if floored == branch:
        return False
    with open(BUDGET, "w", encoding="utf-8", newline="") as f:
        f.write(json.dumps(floored, indent=2) + "\n")
    return True


@dataclass
class Outcome:
    status: str  # up-to-date | skipped | merged | conflict | workflows | push-failed
    files: list[str] = field(default_factory=list)
    resolved: list[str] = field(default_factory=list)


def merge_main_into(branch_ref: str, main_ref: str, draft: bool, branch_name: str) -> Outcome:
    """Merges main into a detached checkout of the branch; leaves HEAD on the result."""
    if git("merge-base", "--is-ancestor", main_ref, branch_ref, check=False).returncode == 0:
        return Outcome("up-to-date")
    git("checkout", "-q", "--detach", branch_ref)
    message = f"Merge main into {branch_name}"
    result = git("merge", "--no-ff", "--no-edit", "-m", message, main_ref, check=False)
    resolved: list[str] = []
    if result.returncode != 0:
        conflicted = git("diff", "--name-only", "--diff-filter=U").stdout.split()
        stuck = [p for p in conflicted if not auto_resolvable(p)]
        if not conflicted or stuck:
            git("merge", "--abort", check=False)
            return Outcome("conflict", stuck or ["(merge failed)"])
        for path in conflicted:
            try:
                with open(path, encoding="utf-8") as f:
                    text = sync_upstream.resolve_text(path, f.read())
            except (OSError, ValueError):
                text = None
            if text is None or "<<<<<<<" in text:
                git("merge", "--abort", check=False)
                return Outcome("conflict", [path])
            with open(path, "w", encoding="utf-8", newline="") as f:
                f.write(text)
            git("add", "--", path)
        resolved = conflicted
        git("commit", "-q", "--no-edit", "-m", message + "\n\nBoth sides kept in: " + ", ".join(resolved))
    elif draft:
        # A draft that merges cleanly is left alone until it is ready for review.
        git("reset", "-q", "--hard", branch_ref)
        return Outcome("skipped")
    if apply_budget_floor(main_ref):
        git("add", "--", BUDGET)
        git("commit", "-q", "--amend", "--no-edit")
    return Outcome("merged", resolved=resolved)


def changed_workflows(old: str, new: str) -> list[str]:
    names = git("diff", "--name-only", old, new).stdout.split()
    return [p for p in names if p.startswith(".github/workflows/")]


# ---------------------------------------------------------------------------------------------
# GitHub


class GitHub:
    """The few REST calls the update needs, through the gh CLI (GH_TOKEN in the environment)."""

    def __init__(self, repo: str):
        self.repo = repo

    def api(self, *args: str, check: bool = True) -> subprocess.CompletedProcess:
        return subprocess.run(["gh", "api", *args], check=check, capture_output=True, text=True)

    def open_prs(self) -> list[dict]:
        prs, page = [], 1
        while True:
            out = self.api(f"repos/{self.repo}/pulls?state=open&base=main&per_page=100&page={page}")
            batch = json.loads(out.stdout)
            prs.extend(batch)
            if len(batch) < 100:
                return prs
            page += 1

    def pr(self, number: int) -> dict:
        return json.loads(self.api(f"repos/{self.repo}/pulls/{number}").stdout)

    def add_label(self, number: int) -> None:
        self.api(
            "-X", "POST", f"repos/{self.repo}/labels", "-f", f"name={LABEL}", "-f", "color=d93f0b",
            "-f", "description=Does not merge cleanly with main; see the bot comment",
            check=False,
        )
        self.api("-X", "POST", f"repos/{self.repo}/issues/{number}/labels", "-f", f"labels[]={LABEL}")

    def remove_label(self, number: int) -> None:
        self.api("-X", "DELETE", f"repos/{self.repo}/issues/{number}/labels/{LABEL}", check=False)

    def comment(self, number: int, body: str) -> None:
        self.api("-X", "POST", f"repos/{self.repo}/issues/{number}/comments", "-f", f"body={body}")

    def start_ci(self, branch: str) -> None:
        self.api(
            "-X", "POST", f"repos/{self.repo}/actions/workflows/{CI_WORKFLOW}/dispatches",
            "-f", f"ref={branch}",
        )


def conflict_comment(files: list[str], workflows: bool) -> str:
    listed = ", ".join(f"`{f}`" for f in files)
    if workflows:
        reason = (
            f"`main` changed workflow files ({listed}), which this workflow's token may not push. "
            "Merge `origin/main` into this branch yourself (`git fetch origin main && git merge "
            "origin/main`) and push."
        )
    else:
        reason = (
            f"This branch no longer merges cleanly with `main`: {listed} changed on both sides. "
            "Merge `origin/main` into the branch, resolve these by hand and push. (CHANGELOG.md, "
            "changelog.d, docs/MOD_NOTES.md, translation bundles and the budget file are resolved "
            "automatically; these could not be.)"
        )
    return f"{MARKER}\n{reason}\n\nThe `{LABEL}` label goes away by itself once the branch merges cleanly."


def update_prs(gh, repo: str, only: int | None, dry_run: bool, start_ci: bool,
               push_workflows: bool) -> list[str]:
    report = []
    git("fetch", "-q", "origin", "+refs/heads/main:refs/remotes/origin/main")
    prs = [gh.pr(only)] if only else gh.open_prs()
    for pr in prs:
        number, branch = pr["number"], pr["head"]["ref"]
        if pr.get("state") != "open" or pr["base"]["ref"] != "main":
            continue
        if (pr["head"].get("repo") or {}).get("full_name") != repo:
            report.append(f"#{number}: from a fork, skipped")
            continue
        fetched = git("fetch", "-q", "origin", f"+refs/heads/{branch}:refs/remotes/origin/{branch}",
                      check=False)
        if fetched.returncode != 0:
            report.append(f"#{number}: branch {branch} could not be fetched")
            continue
        labels = {l["name"] for l in pr.get("labels", [])}
        old = git("rev-parse", f"origin/{branch}").stdout.strip()
        outcome = merge_main_into(f"origin/{branch}", "origin/main", pr.get("draft", False), branch)
        if outcome.status == "merged" and not push_workflows:
            workflows = changed_workflows(old, "HEAD")
            if workflows:
                outcome = Outcome("workflows", workflows)
        if outcome.status == "merged" and not dry_run:
            pushed = git("push", "-q", "origin", f"HEAD:refs/heads/{branch}", check=False)
            if pushed.returncode != 0:
                # Usually someone pushed meanwhile (not a fast-forward any more); the next run
                # looks again.
                lines = pushed.stderr.strip().splitlines()
                outcome = Outcome("push-failed", lines[-1:] or ["push refused"])
        if outcome.status in ("conflict", "workflows"):
            if not dry_run and LABEL not in labels:
                gh.add_label(number)
                gh.comment(number, conflict_comment(outcome.files, outcome.status == "workflows"))
        elif outcome.status in ("merged", "up-to-date", "skipped") and LABEL in labels and not dry_run:
            gh.remove_label(number)
        if outcome.status == "merged" and start_ci and not dry_run:
            gh.start_ci(branch)
        detail = ", ".join(outcome.files or outcome.resolved)
        report.append(f"#{number} ({branch}): {outcome.status}" + (f" [{detail}]" if detail else ""))
        git("checkout", "-q", "--detach", "origin/main")
    return report


# ---------------------------------------------------------------------------------------------


def main(argv: list[str] | None = None) -> int:
    p = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    sub = p.add_subparsers(dest="command", required=True)
    sub.add_parser("tidy-main")
    u = sub.add_parser("update-prs")
    u.add_argument("--repo", required=True)
    u.add_argument("--pr", type=int)
    u.add_argument("--dry-run", action="store_true")
    u.add_argument("--no-start-ci", action="store_true",
                   help="the push token starts workflows itself (a personal token)")
    args = p.parse_args(argv)
    if args.command == "tidy-main":
        tidy_main(Path.cwd())
        return 0
    report = update_prs(GitHub(args.repo), args.repo, args.pr, args.dry_run,
                        start_ci=not args.no_start_ci, push_workflows=args.no_start_ci)
    text = "\n".join(f"- {line}" for line in report) or "- no open pull requests into main"
    print(text)
    summary = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary:
        with open(summary, "a", encoding="utf-8") as f:
            f.write("### Open pull requests\n\n" + text + "\n")
    return 0


if __name__ == "__main__":
    sys.exit(main())
