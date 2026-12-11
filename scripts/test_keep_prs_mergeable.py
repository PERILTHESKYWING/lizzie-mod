import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

sys.dont_write_bytecode = True
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import keep_prs_mergeable as kpm  # noqa: E402

SCRIPTS = Path(__file__).resolve().parent
BUDGET = {
    "_comment": "bounds",
    "max_lines": {"src/main/java/featurecat/lizzie/A.java": 3},
    "max_static_references": {"Lizzie.config": 0},
}


def git(cwd, *args):
    return subprocess.run(
        ["git", *args], cwd=cwd, check=True, capture_output=True, text=True
    ).stdout.strip()


class FoldTest(unittest.TestCase):
    def test_entries_go_to_the_top_of_unreleased_newest_first(self):
        text = "# Changelog\n\nIntro.\n\n## Unreleased\n\n- old entry\n\n## 1.0\n\n- shipped\n"
        out = kpm.fold_entries(text, ["- newest\n", "- older\n  wrapped line\n"])
        self.assertEqual(
            "# Changelog\n\nIntro.\n\n## Unreleased\n\n- newest\n- older\n  wrapped line\n"
            "- old entry\n\n## 1.0\n\n- shipped\n",
            out,
        )

    def test_a_missing_unreleased_section_is_started_above_the_last_release(self):
        text = "# Changelog\n\n## 1.0\n\n- shipped\n"
        out = kpm.fold_entries(text, ["- new\n"])
        self.assertEqual("# Changelog\n\n## Unreleased\n\n- new\n\n## 1.0\n\n- shipped\n", out)

    def test_no_entries_leave_the_changelog_alone(self):
        self.assertEqual("x\n", kpm.fold_entries("x\n", []))

    def test_an_empty_unreleased_keeps_a_blank_line_before_the_next_heading(self):
        out = kpm.fold_entries("## Unreleased\n\n## 1.0\n", ["- new\n"])
        self.assertEqual("## Unreleased\n\n- new\n\n## 1.0\n", out)


class BudgetFloorTest(unittest.TestCase):
    def test_a_branch_keeps_its_raises_but_not_its_tightenings(self):
        branch = {"_comment": "b", "max_lines": {"a": 5, "b": 9, "new": 4}, "max_unlisted": 10}
        main = {"_comment": "m", "max_lines": {"a": 7, "b": 8}, "max_unlisted": 12}
        self.assertEqual(
            {"_comment": "b", "max_lines": {"a": 7, "b": 9, "new": 4}, "max_unlisted": 12},
            kpm.floor_budgets(branch, main),
        )


class RepoTest(unittest.TestCase):
    """Throwaway origin + clone, with the real scripts copied in (tidy-main runs the budget check)."""

    def setUp(self):
        self.root = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.root, ignore_errors=True)
        self.origin = self.root / "origin.git"
        git(self.root, "init", "-q", "--bare", "-b", "main", str(self.origin))
        seed = self.root / "seed"
        git(self.root, "clone", "-q", str(self.origin), str(seed))
        self.configure(seed)
        (seed / "scripts").mkdir()
        for name in ("check_architecture_budget.py", "sync_upstream.py", "keep_prs_mergeable.py"):
            shutil.copy(SCRIPTS / name, seed / "scripts" / name)
        self.write(seed, "scripts/architecture_budget.json", json.dumps(BUDGET, indent=2) + "\n")
        self.write(seed, "src/main/java/featurecat/lizzie/A.java", "class A {}\n")
        self.write(seed, "CHANGELOG.md", "# Changelog\n\n## Unreleased\n\n- base entry\n")
        self.write(seed, "Main.java", "base()\n")
        self.write(seed, "docs/MOD_NOTES.md", "# Notes\n\n- base note\n")
        git(seed, "add", "-A")
        git(seed, "commit", "-qm", "base")
        git(seed, "push", "-q", "origin", "main")
        self.seed = seed
        self.work = self.root / "work"
        git(self.root, "clone", "-q", str(self.origin), str(self.work))
        self.configure(self.work)
        self.cwd = os.getcwd()
        self.addCleanup(os.chdir, self.cwd)

    @staticmethod
    def configure(repo):
        git(repo, "config", "user.email", "t@example.invalid")
        git(repo, "config", "user.name", "t")

    @staticmethod
    def write(repo, path, text):
        target = Path(repo) / path
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(text, encoding="utf-8")

    def commit_on(self, branch, files, message, base="origin/main"):
        git(self.seed, "fetch", "-q", "origin")
        git(self.seed, "checkout", "-q", "-B", branch, base)
        for path, text in files.items():
            if text is None:
                (self.seed / path).unlink()
            else:
                self.write(self.seed, path, text)
        git(self.seed, "add", "-A")
        git(self.seed, "commit", "-qm", message)
        git(self.seed, "push", "-q", "-f", "origin", f"HEAD:refs/heads/{branch}")

    def read_origin(self, ref, path):
        return git(self.origin, "show", f"{ref}:{path}")


class TidyMainTest(RepoTest):
    def test_fragments_are_folded_and_budgets_tightened(self):
        self.commit_on("main", {"changelog.d/one.md": "- first fix\n"}, "one")
        self.commit_on("main", {"changelog.d/two.md": "- second fix\n"}, "two")
        git(self.work, "pull", "-q", "origin", "main")
        os.chdir(self.work)
        self.assertTrue(kpm.tidy_main(self.work))
        changelog = (self.work / "CHANGELOG.md").read_text(encoding="utf-8")
        self.assertIn("## Unreleased\n\n- second fix\n- first fix\n- base entry\n", changelog)
        self.assertEqual([], list((self.work / "changelog.d").glob("*.md")))
        budget = json.loads((self.work / "scripts/architecture_budget.json").read_text())
        self.assertEqual(1, budget["max_lines"]["src/main/java/featurecat/lizzie/A.java"])
        self.assertEqual("", git(self.work, "status", "--porcelain"), "everything is committed")
        self.assertFalse(kpm.tidy_main(self.work), "a second run finds nothing to do")

    def test_reused_or_nested_fragments_are_folded_once(self):
        self.commit_on("main", {"changelog.d/claude/topic.md": "- nested fix\n"}, "nested")
        self.commit_on("main", {"changelog.d/again.md": "- base entry\n- brand new\n"}, "again")
        git(self.work, "pull", "-q", "origin", "main")
        os.chdir(self.work)
        self.assertTrue(kpm.tidy_main(self.work))
        changelog = (self.work / "CHANGELOG.md").read_text(encoding="utf-8")
        self.assertEqual(1, changelog.count("- base entry"), "an entry already there is not repeated")
        self.assertIn("- brand new\n", changelog)
        self.assertIn("- nested fix\n", changelog)
        self.assertFalse((self.work / "changelog.d" / "claude").exists())


class FakeGitHub:
    def __init__(self, prs):
        self.prs = prs
        self.calls = []

    def open_prs(self):
        return self.prs

    def pr(self, number):
        return next(p for p in self.prs if p["number"] == number)

    def add_label(self, number):
        self.calls.append(("label", number))

    def remove_label(self, number):
        self.calls.append(("unlabel", number))

    def comment(self, number, body):
        self.calls.append(("comment", number, body))

    def start_ci(self, branch):
        self.calls.append(("ci", branch))


def pr(number, branch, draft=False, labels=(), repo="me/mod"):
    return {
        "number": number,
        "state": "open",
        "draft": draft,
        "base": {"ref": "main"},
        "head": {"ref": branch, "repo": {"full_name": repo}},
        "labels": [{"name": n} for n in labels],
    }


class UpdatePrsTest(RepoTest):
    def run_update(self, prs, **kw):
        gh = FakeGitHub(prs)
        os.chdir(self.work)
        report, ok = kpm.update_prs(gh, "me/mod", None, False, start_ci=True, push_workflows=False,
                                    **kw)
        self.ok = ok
        return gh, report

    def test_adjacent_changelog_and_notes_lines_merge_and_ci_starts(self):
        self.commit_on(
            "feature",
            {
                "CHANGELOG.md": "# Changelog\n\n## Unreleased\n\n- feature entry\n- base entry\n",
                "docs/MOD_NOTES.md": "# Notes\n\n- base note\n- feature note\n",
            },
            "feature",
        )
        self.commit_on(
            "main",
            {
                "CHANGELOG.md": "# Changelog\n\n## Unreleased\n\n- main entry\n- base entry\n",
                "docs/MOD_NOTES.md": "# Notes\n\n- base note\n- main note\n",
            },
            "main moved",
        )
        gh, report = self.run_update([pr(7, "feature", draft=True, labels=[kpm.LABEL])])
        self.assertIn("merged", report[0])
        changelog = self.read_origin("feature", "CHANGELOG.md")
        self.assertIn("- feature entry\n- main entry\n- base entry", changelog)
        notes = self.read_origin("feature", "docs/MOD_NOTES.md")
        self.assertIn("- feature note", notes)
        self.assertIn("- main note", notes)
        self.assertIn(("ci", "feature"), gh.calls)
        self.assertIn(("unlabel", 7), gh.calls)

    def test_code_conflicts_are_labelled_once_and_the_branch_is_left_alone(self):
        self.commit_on("feature", {"Main.java": "feature()\n"}, "feature")
        before = git(self.origin, "rev-parse", "feature")
        self.commit_on("main", {"Main.java": "main()\n"}, "main moved")
        gh, report = self.run_update([pr(8, "feature")])
        self.assertIn("conflict", report[0])
        self.assertEqual(before, git(self.origin, "rev-parse", "feature"))
        self.assertIn(("label", 8), gh.calls)
        comments = [c for c in gh.calls if c[0] == "comment"]
        self.assertEqual(1, len(comments))
        self.assertIn("`Main.java`", comments[0][2])
        self.assertTrue(comments[0][2].startswith(kpm.MARKER))
        gh, _ = self.run_update([pr(8, "feature", labels=[kpm.LABEL])])
        self.assertEqual([], gh.calls, "already labelled: no second comment")
        self.assertEqual("", git(self.work, "status", "--porcelain"), "the checkout is left clean")

    def test_a_clean_draft_waits_but_a_ready_pr_is_brought_up_to_date(self):
        self.commit_on("draft", {"draft.txt": "d\n"}, "draft")
        self.commit_on("ready", {"ready.txt": "r\n"}, "ready")
        before = git(self.origin, "rev-parse", "draft")
        self.commit_on("main", {"other.txt": "o\n"}, "main moved")
        gh, report = self.run_update([pr(1, "draft", draft=True), pr(2, "ready")])
        self.assertIn("skipped", report[0])
        self.assertIn("merged", report[1])
        self.assertEqual(before, git(self.origin, "rev-parse", "draft"))
        main = git(self.origin, "rev-parse", "main")
        git(self.origin, "merge-base", "--is-ancestor", main, "ready")
        self.assertEqual([("ci", "ready")], gh.calls)

    def test_branch_budget_tightenings_give_way_to_main(self):
        tighter = json.loads(json.dumps(BUDGET))
        tighter["max_lines"]["src/main/java/featurecat/lizzie/A.java"] = 1
        self.commit_on(
            "ready",
            {"scripts/architecture_budget.json": json.dumps(tighter, indent=2) + "\n"},
            "tighten in the PR",
        )
        self.commit_on("main", {"other.txt": "o\n"}, "main moved")
        self.run_update([pr(3, "ready")])
        merged = json.loads(self.read_origin("ready", "scripts/architecture_budget.json"))
        self.assertEqual(BUDGET, merged, "the branch now carries main's numbers")

    def test_budget_conflicts_resolve_to_main_numbers(self):
        def budget(n):
            b = json.loads(json.dumps(BUDGET))
            b["max_lines"]["src/main/java/featurecat/lizzie/A.java"] = n
            return {"scripts/architecture_budget.json": json.dumps(b, indent=2) + "\n"}

        self.commit_on("draft", budget(1), "tightened in the PR")
        self.commit_on("main", budget(2), "tightened on main")
        gh, report = self.run_update([pr(10, "draft", draft=True)])
        self.assertIn("merged", report[0])
        merged = json.loads(self.read_origin("draft", "scripts/architecture_budget.json"))
        self.assertEqual(2, merged["max_lines"]["src/main/java/featurecat/lizzie/A.java"])

    def test_a_clean_pr_behind_workflow_changes_is_left_alone_without_a_label(self):
        # The workflow token may not push workflow files, but GitHub can merge this PR as it is.
        self.commit_on("ready", {"ready.txt": "r\n"}, "ready")
        before = git(self.origin, "rev-parse", "ready")
        self.commit_on("main", {".github/workflows/ci.yml": "name: ci\n"}, "workflow")
        gh, report = self.run_update([pr(4, "ready")])
        self.assertIn("behind", report[0])
        self.assertEqual(before, git(self.origin, "rev-parse", "ready"))
        self.assertEqual([], gh.calls)

    def test_a_conflict_that_needs_workflow_changes_pushed_is_left_to_a_person(self):
        self.commit_on(
            "ready",
            {"CHANGELOG.md": "# Changelog\n\n## Unreleased\n\n- pr entry\n- base entry\n"},
            "ready",
        )
        before = git(self.origin, "rev-parse", "ready")
        self.commit_on(
            "main",
            {
                ".github/workflows/ci.yml": "name: ci\n",
                "CHANGELOG.md": "# Changelog\n\n## Unreleased\n\n- main entry\n- base entry\n",
            },
            "workflow",
        )
        gh, report = self.run_update([pr(4, "ready")])
        self.assertIn("workflows", report[0])
        self.assertEqual(before, git(self.origin, "rev-parse", "ready"))
        self.assertEqual(["comment", "label"], [c[0] for c in gh.calls])

    def test_both_sides_editing_the_same_note_is_not_merged_by_keeping_both(self):
        self.commit_on("ready", {"docs/MOD_NOTES.md": "# Notes\n\n- base note, pr wording\n"}, "pr")
        self.commit_on("main", {"docs/MOD_NOTES.md": "# Notes\n\n- base note, main wording\n"}, "m")
        gh, report = self.run_update([pr(9, "ready")])
        self.assertIn("conflict", report[0])
        self.assertIn("docs/MOD_NOTES.md", report[0])
        self.assertIn(("label", 9), gh.calls)

    def test_one_failing_pr_does_not_stop_the_others(self):
        self.commit_on("bad", {"Main.java": "bad()\n"}, "bad")
        self.commit_on("good", {"good.txt": "g\n"}, "good")
        self.commit_on("main", {"Main.java": "main()\n"}, "main moved")

        class Flaky(FakeGitHub):
            def comment(self, number, body):
                raise RuntimeError("HTTP 502")

        gh = Flaky([pr(1, "bad"), pr(2, "good")])
        os.chdir(self.work)
        report, ok = kpm.update_prs(gh, "me/mod", None, False, start_ci=True, push_workflows=False)
        self.assertFalse(ok)
        self.assertIn("error", report[0])
        self.assertIn("merged", report[1])
        self.assertNotIn(("label", 1), gh.calls, "no label without the comment")
        self.assertEqual("", git(self.work, "status", "--porcelain"))

    def test_up_to_date_and_fork_prs_are_not_touched(self):
        self.commit_on("ready", {"ready.txt": "r\n"}, "ready")
        gh, report = self.run_update([pr(5, "ready"), pr(6, "fork-branch", repo="someone/fork")])
        self.assertIn("up-to-date", report[0])
        self.assertIn("fork", report[1])
        self.assertEqual([], gh.calls)


class WorkflowTest(unittest.TestCase):
    WORKFLOW = SCRIPTS.parent / ".github" / "workflows" / "keep-prs-mergeable.yml"

    def test_run_scripts_take_values_from_the_environment(self):
        # Branch names and PR numbers come from pull requests; pasting them into a script with
        # ${{ }} would run whatever shell they contain, with a token that can push.
        lines = self.WORKFLOW.read_text(encoding="utf-8").splitlines()
        scripts = []
        for i, line in enumerate(lines):
            m = re.match(r"^(\s*)(?:- )?run: ?(.*)$", line)
            if not m:
                continue
            indent, body = len(m.group(1)), [m.group(2)]
            for following in lines[i + 1 :]:
                if following.strip() and len(following) - len(following.lstrip()) <= indent:
                    break
                body.append(following)
            scripts.append("\n".join(body))
        self.assertTrue(any("update-prs" in s for s in scripts))
        for script in scripts:
            self.assertNotIn("${{", script)

    def test_ci_can_be_started_on_an_updated_branch(self):
        ci = (SCRIPTS.parent / ".github" / "workflows" / "ci.yml").read_text(encoding="utf-8")
        self.assertRegex(ci, r"(?m)^  workflow_dispatch:")


if __name__ == "__main__":
    unittest.main()
