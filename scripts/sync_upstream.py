#!/usr/bin/env python3
"""Merge the original project (wimi321/lizzieyzy-next) into this mod's main branch.

Used by .github/workflows/sync-upstream.yml. Only conflicts that are known to be harmless are
resolved automatically:

* translation bundles and CLAUDE.md, where both sides added lines next to each other: both sides
  are kept (ours first);
* scripts/architecture_budget.json: each conflicting budget takes the larger value, and the
  budgets are tightened to the merged code afterwards.

The mod has its own front page, documents and pictures, so the original's are not taken over:

* files of the mod's own page (OWN_FILES) stay as the mod wrote them;
* documents, pictures and release notes (DOCUMENTS) that the mod does not have are left out, also
  when the original changes one that was removed here; where both sides changed a guide in docs/,
  the mod's stays.

Anything else (code, workflows, ...) stops the merge so a person can look at it. Merges that
change .github/workflows are also left to a person: the workflow token may not push them.

Usage: python3 scripts/sync_upstream.py merge [--upstream URL] [--branch main]
Prints key=value lines (status=up-to-date|merged|conflict, files=...) and appends them to
$GITHUB_OUTPUT when set.
"""
import argparse
import json
import os
import re
import subprocess
import sys

UPSTREAM = "https://github.com/wimi321/lizzieyzy-next.git"
CONFLICT = re.compile(r"<<<<<<< [^\n]*\n(.*?)=======\n(.*?)>>>>>>> [^\n]*\n", re.S)

# The mod wrote these itself: a merge never changes them.
OWN_FILES = re.compile(
    r"README\.md|CHANGELOG\.md|CONTRIBUTING\.md|SECURITY\.md|packaging/PROJECT_INFO\.txt"
    r"|\.github/ISSUE_TEMPLATE/.*|docs/DEVELOPMENT\.md"
)
# Papers and pictures of the original project: only the ones the mod kept are merged. The pictures of
# the original's download page belong to a script (scripts/r2_release.py).
DOCUMENTS = re.compile(
    r"[^/]+\.(md|png|pdf|svg)|docs/.*|assets/(?!download-page).*|\.github/(CODEOWNERS|release\.yml)"
    r"|\.github/(ISSUE_TEMPLATE|release-notes|release-requests)/.*"
)


def union_lines(ours, theirs):
    """Both sides' added lines: ours first, then theirs that ours does not already have."""
    a = ours.splitlines(True)
    return "".join(a + [line for line in theirs.splitlines(True) if line not in a])


def max_budgets(ours, theirs):
    """Both sides' budgets: every number takes the larger value, anything else keeps ours."""
    if isinstance(ours, dict) and isinstance(theirs, dict):
        merged = {k: max_budgets(v, theirs[k]) if k in theirs else v for k, v in ours.items()}
        merged.update({k: v for k, v in theirs.items() if k not in ours})
        return merged
    if type(ours) is int and type(theirs) is int:
        return max(ours, theirs)
    return ours


def conflict_side(text, side):
    """The whole file as one side of every conflict block has it (1 = ours, 2 = theirs)."""
    return CONFLICT.sub(lambda m: m.group(side), text)


def auto_resolvable(path):
    return (
        path == "CLAUDE.md"
        or path == "scripts/architecture_budget.json"
        or re.fullmatch(r"src/main/resources/l10n/DisplayStrings[A-Za-z_]*\.properties", path)
        is not None
    )


def resolve_text(path, text):
    """Resolves all conflict blocks of an auto-resolvable file's text."""
    if path == "scripts/architecture_budget.json":
        # Merged as JSON, not line by line: a conflict block can span a section boundary.
        ours, theirs = (
            json.loads(re.sub(r",(\s*})", r"\1", conflict_side(text, side))) for side in (1, 2)
        )
        return json.dumps(max_budgets(ours, theirs), indent=2) + "\n"
    return CONFLICT.sub(lambda m: union_lines(m.group(1), m.group(2)), text)


def git(*args, check=True):
    return subprocess.run(["git", *args], check=check, capture_output=True, text=True)


def names(*args):
    """The paths a git command prints with -z, so names with spaces or other letters stay whole."""
    return [p for p in git(*args, "-z").stdout.split("\0") if p]


def keep_own_documents(before):
    """Puts the mod's own page back as it was in `before` and leaves out the original's papers."""
    ours = set(names("ls-tree", "-r", "--name-only", before))
    changed = set(names("diff", "--name-only", "--no-renames", before))
    conflicted = set(names("diff", "--name-only", "--diff-filter=U"))
    for path in sorted(changed | conflicted):
        if path in ours and OWN_FILES.fullmatch(path):
            git("checkout", before, "--", path)
        elif path not in ours and DOCUMENTS.fullmatch(path):
            git("rm", "-qf", "--ignore-unmatch", "--", path)
        elif path in conflicted and path.startswith("docs/"):
            git("checkout", before, "--", path)


def emit(**values):
    lines = [f"{k}={v}" for k, v in values.items()]
    print("\n".join(lines))
    out = os.environ.get("GITHUB_OUTPUT")
    if out:
        with open(out, "a", encoding="utf-8") as f:
            f.write("\n".join(lines) + "\n")


def merge(upstream, branch):
    git("fetch", "--no-tags", upstream, f"{branch}:refs/remotes/upstream/{branch}")
    target = f"upstream/{branch}"
    if git("merge-base", "--is-ancestor", target, "HEAD", check=False).returncode == 0:
        emit(status="up-to-date", files="")
        return 0
    behind = git("rev-list", "--count", f"HEAD..{target}").stdout.strip()
    before = git("rev-parse", "HEAD").stdout.strip()
    result = git("merge", "--no-edit", "--no-ff", target, check=False)
    if result.returncode != 0:
        started = git("rev-parse", "-q", "--verify", "MERGE_HEAD", check=False).returncode == 0
        if started:
            keep_own_documents(before)
        conflicted = names("diff", "--name-only", "--diff-filter=U")
        stuck = [p for p in conflicted if not auto_resolvable(p)]
        if not started or stuck:
            git("merge", "--abort", check=False)
            emit(status="conflict", files=",".join(stuck or ["(merge failed)"]), behind=behind)
            return 0
        for path in conflicted:
            with open(path, encoding="utf-8") as f:
                text = f.read()
            try:
                text = resolve_text(path, text)
            except ValueError:  # e.g. a budget file that is not valid JSON on one side
                text = None
            if text is None or "<<<<<<<" in text:
                git("merge", "--abort", check=False)
                emit(status="conflict", files=path, behind=behind)
                return 0
            with open(path, "w", encoding="utf-8", newline="") as f:
                f.write(text)
            git("add", path)
        git("commit", "--no-edit")
    else:
        keep_own_documents(before)
        if git("status", "--porcelain", "--untracked-files=no").stdout.strip():
            git("commit", "--amend", "--no-edit")
    # The workflow token may not push workflow changes; leave those merges to a person.
    workflows = [
        p for p in git("diff", "--name-only", before, "HEAD").stdout.split()
        if p.startswith(".github/workflows/")
    ]
    if workflows:
        git("reset", "--hard", before)
        emit(status="conflict", files="workflows:" + ",".join(workflows), behind=behind)
        return 0
    subprocess.run(
        [sys.executable, "scripts/check_architecture_budget.py", "--tighten"], check=False
    )
    if git("status", "--porcelain").stdout.strip():
        git("commit", "-am", "chore: tighten architecture budgets after the upstream merge")
    emit(status="merged", files="", behind=behind)
    return 0


def main(argv=None):
    p = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    p.add_argument("command", choices=["merge"])
    p.add_argument("--upstream", default=UPSTREAM)
    p.add_argument("--branch", default="main")
    args = p.parse_args(argv)
    return merge(args.upstream, args.branch)


if __name__ == "__main__":
    sys.exit(main())
