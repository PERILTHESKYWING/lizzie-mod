import json
import os
import re
import subprocess
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import sync_upstream  # noqa: E402


class ResolveTest(unittest.TestCase):
    def test_translation_conflicts_keep_both_sides(self):
        text = (
            "A=1\n<<<<<<< HEAD\nMod.key=mod\n=======\nUp.key=up\nMod.key=mod\n"
            ">>>>>>> upstream/main\nZ=9\n"
        )
        out = sync_upstream.resolve_text("src/main/resources/l10n/DisplayStrings_ko.properties", text)
        self.assertEqual("A=1\nMod.key=mod\nUp.key=up\nZ=9\n", out)

    def test_budget_conflicts_take_the_larger_value(self):
        text = (
            '{\n  "max_lines": {\n<<<<<<< HEAD\n    "a.java": 10,\n    "b.java": 5,\n'
            '=======\n    "a.java": 12,\n    "b.java": 4,\n    "c.java": 7,\n'
            ">>>>>>> upstream/main\n  }\n}\n"
        )
        out = json.loads(sync_upstream.resolve_text("scripts/architecture_budget.json", text))
        self.assertEqual({"a.java": 12, "b.java": 5, "c.java": 7}, out["max_lines"])

    def test_budget_conflicts_across_sections_keep_every_section(self):
        # Both sides tightened budgets on either side of a section boundary (--tighten rewrites many
        # entries at once), so the conflict block spans "}," and the next section's opening line.
        text = (
            '{\n  "max_lines": {\n    "a.java": 10,\n'
            '<<<<<<< HEAD\n    "b.java": 6\n  },\n  "max_static_references": {\n'
            '    "Lizzie.config": 90,\n'
            '=======\n    "b.java": 8\n  },\n  "max_static_references": {\n'
            '    "Lizzie.config": 100,\n'
            '>>>>>>> upstream/main\n    "Lizzie.frame": 50\n  }\n}\n'
        )
        out = json.loads(sync_upstream.resolve_text("scripts/architecture_budget.json", text))
        self.assertEqual({"a.java": 10, "b.java": 8}, out["max_lines"])
        self.assertEqual({"Lizzie.config": 100, "Lizzie.frame": 50}, out["max_static_references"])

    def test_budget_conflicts_keep_non_budget_lines(self):
        text = (
            "{\n<<<<<<< HEAD\n"
            '  "_comment": "mod note",\n  "max_unlisted_file_lines": 2100,\n'
            "=======\n"
            '  "_comment": "upstream note",\n  "max_unlisted_file_lines": 2000,\n'
            '>>>>>>> upstream/main\n  "max_lines": {\n    "a.java": 10\n  }\n}\n'
        )
        out = json.loads(sync_upstream.resolve_text("scripts/architecture_budget.json", text))
        self.assertEqual("mod note", out["_comment"])
        self.assertEqual(2100, out["max_unlisted_file_lines"])
        self.assertEqual({"a.java": 10}, out["max_lines"])

    def test_only_known_files_are_resolved_automatically(self):
        self.assertTrue(sync_upstream.auto_resolvable("CLAUDE.md"))
        self.assertTrue(
            sync_upstream.auto_resolvable("src/main/resources/l10n/DisplayStrings_zh_TW.properties")
        )
        self.assertFalse(sync_upstream.auto_resolvable("src/main/java/featurecat/lizzie/Lizzie.java"))
        self.assertFalse(sync_upstream.auto_resolvable(".github/workflows/ci.yml"))


class WorkflowTest(unittest.TestCase):
    WORKFLOW = os.path.join(
        os.path.dirname(os.path.abspath(__file__)), "..", ".github", "workflows", "sync-upstream.yml"
    )

    def run_scripts(self):
        """The shell scripts of the workflow's run: steps."""
        with open(self.WORKFLOW, encoding="utf-8") as f:
            lines = f.read().splitlines()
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
        return scripts

    def test_run_scripts_take_outputs_from_the_environment(self):
        # Conflicting file names come from the original project; pasting them into a script with
        # ${{ }} would run whatever shell a file name contains, with a token that can push to main.
        scripts = self.run_scripts()
        self.assertTrue(any("gh issue create" in s for s in scripts))
        for script in scripts:
            self.assertNotIn("${{", script)


class MergeTest(unittest.TestCase):
    """Runs the real merge against throwaway repositories."""

    def run_git(self, cwd, *args):
        subprocess.run(["git", *args], cwd=cwd, check=True, capture_output=True)

    def make_repos(self, ours_change, theirs_change, path="CLAUDE.md"):
        root = tempfile.mkdtemp()
        up = os.path.join(root, "up")
        os.makedirs(up)
        self.run_git(up, "init", "-q", "-b", "main")
        self.run_git(up, "config", "user.email", "t@example.invalid")
        self.run_git(up, "config", "user.name", "t")
        os.makedirs(os.path.join(up, "scripts"))
        with open(os.path.join(up, path), "w") as f:
            f.write("# Log\n\nbase\n")
        with open(os.path.join(up, "scripts", "check_architecture_budget.py"), "w") as f:
            f.write("print('ok')\n")
        self.run_git(up, "add", "-A")
        self.run_git(up, "commit", "-qm", "base")
        mod = os.path.join(root, "mod")
        self.run_git(root, "clone", "-q", up, mod)
        self.run_git(mod, "config", "user.email", "t@example.invalid")
        self.run_git(mod, "config", "user.name", "t")
        with open(os.path.join(mod, path), "w") as f:
            f.write("# Log\n\n" + ours_change + "base\n")
        self.run_git(mod, "commit", "-qam", "mod")
        with open(os.path.join(up, path), "w") as f:
            f.write("# Log\n\n" + theirs_change + "base\n")
        self.run_git(up, "commit", "-qam", "upstream")
        return up, mod

    def merge(self, up, mod):
        out = subprocess.run(
            [sys.executable, os.path.abspath(sync_upstream.__file__), "merge", "--upstream", up],
            cwd=mod,
            capture_output=True,
            text=True,
            env={**os.environ, "GITHUB_OUTPUT": ""},
        )
        return dict(line.split("=", 1) for line in out.stdout.split() if "=" in line)

    def test_lines_added_next_to_each_other_merge(self):
        up, mod = self.make_repos("- mod entry\n", "- upstream entry\n")
        self.assertEqual("merged", self.merge(up, mod)["status"])
        with open(os.path.join(mod, "CLAUDE.md")) as f:
            text = f.read()
        self.assertIn("- mod entry", text)
        self.assertIn("- upstream entry", text)
        self.assertEqual("up-to-date", self.merge(up, mod)["status"])

    def test_the_changelog_stays_the_mods(self):
        up, mod = self.make_repos("- mod entry\n", "- upstream entry\n", path="CHANGELOG.md")
        self.assertEqual("merged", self.merge(up, mod)["status"])
        with open(os.path.join(mod, "CHANGELOG.md")) as f:
            self.assertEqual("# Log\n\n- mod entry\nbase\n", f.read())

    def test_workflow_changes_are_left_to_a_person(self):
        up, mod = self.make_repos("- mod entry\n", "- upstream entry\n")
        os.makedirs(os.path.join(up, ".github", "workflows"))
        with open(os.path.join(up, ".github", "workflows", "ci.yml"), "w") as f:
            f.write("name: ci\n")
        self.run_git(up, "add", "-A")
        self.run_git(up, "commit", "-qm", "workflow")
        result = self.merge(up, mod)
        self.assertEqual("conflict", result["status"])
        self.assertIn(".github/workflows/ci.yml", result["files"])
        log = subprocess.run(["git", "log", "-1", "--format=%s"], cwd=mod, capture_output=True, text=True)
        self.assertEqual("mod", log.stdout.strip(), "main is left where it was")

    def test_unresolvable_budget_conflicts_stop_the_sync_cleanly(self):
        # Not valid JSON on either side, so the budgets cannot be merged automatically.
        path = "scripts/architecture_budget.json"
        up, mod = self.make_repos('"a": 1\n', '"a": 2\n', path=path)
        result = self.merge(up, mod)
        self.assertEqual("conflict", result.get("status"))
        self.assertEqual(path, result["files"])
        status = subprocess.run(
            ["git", "status", "--porcelain"], cwd=mod, capture_output=True, text=True
        ).stdout
        self.assertEqual("", status.strip(), "an aborted sync leaves the checkout clean")

    def put(self, repo, files, message):
        """Commits files (path to text; None removes the file)."""
        for path, text in files.items():
            full = os.path.join(repo, path)
            if text is None:
                os.remove(full)
                continue
            os.makedirs(os.path.dirname(full), exist_ok=True)
            with open(full, "w") as f:
                f.write(text)
        self.run_git(repo, "add", "-A")
        self.run_git(repo, "commit", "-qm", message)

    def make_repos_with_documents(self):
        """An original whose page and guides the mod replaced or removed."""
        up, mod = self.make_repos("- mod entry\n", "- upstream entry\n")
        self.put(
            up,
            {
                "README.md": "The original's page\n",
                "docs/INSTALL GUIDE.md": "Get it from the original\n",
                "docs/BUILD.md": "one\ntwo\nthree\nfour\nfive\n",
                "scripts/build.sh": "echo build\n",
            },
            "papers",
        )
        self.assertEqual("merged", self.merge(up, mod)["status"])
        self.put(mod, {"README.md": "The original's page\n", "docs/INSTALL GUIDE.md": "x\n",
                       "docs/BUILD.md": "one\ntwo\nthree\nfour\nfive\n"}, "as it was taken over")
        self.put(mod, {"README.md": "The mod's page\n", "docs/INSTALL GUIDE.md": None}, "cleaned")
        return up, mod

    def files(self, repo):
        out = subprocess.run(["git", "ls-files"], cwd=repo, capture_output=True, text=True)
        return out.stdout.splitlines()

    def test_the_originals_papers_do_not_come_back(self):
        up, mod = self.make_repos_with_documents()
        self.put(
            up,
            {
                "README.md": "The original's new page\n",
                "docs/INSTALL GUIDE.md": "Get it from somewhere else\n",
                "docs/qa/new.md": "checked today\n",
                "docs/BUILD.md": "one\ntwo\nthree\nfour\nfive and a half\n",
                ".github/release-notes/next-1.md": "notes\n",
                "scripts/build.sh": "echo better\n",
            },
            "more papers",
        )
        self.assertEqual("merged", self.merge(up, mod)["status"])
        files = self.files(mod)
        for gone in ("INSTALL GUIDE", "docs/qa", "release-notes"):
            self.assertFalse([f for f in files if gone in f], files)
        with open(os.path.join(mod, "README.md")) as f:
            self.assertEqual("The mod's page\n", f.read())
        with open(os.path.join(mod, "scripts", "build.sh")) as f:
            self.assertEqual("echo better\n", f.read(), "the program itself is still merged")
        with open(os.path.join(mod, "docs", "BUILD.md")) as f:
            self.assertIn("and a half", f.read(), "a guide the mod kept is merged as before")
        self.assertEqual("up-to-date", self.merge(up, mod)["status"])

    def test_a_guide_both_sides_changed_stays_as_the_mod_wrote_it(self):
        up, mod = self.make_repos_with_documents()
        self.put(mod, {"docs/BUILD.md": "one\ntwo\nthree\nfour\nour five\n"}, "ours")
        self.put(up, {"docs/BUILD.md": "one\ntwo\nthree\nfour\ntheir five\n"}, "theirs")
        self.assertEqual("merged", self.merge(up, mod)["status"])
        with open(os.path.join(mod, "docs", "BUILD.md")) as f:
            self.assertIn("our five", f.read())

    def test_new_papers_are_left_out_of_a_merge_without_conflicts(self):
        up, mod = self.make_repos_with_documents()
        self.put(up, {"docs/ROADMAP.md": "later\n", "Main.java": "class Main {}\n"}, "news")
        self.assertEqual("merged", self.merge(up, mod)["status"])
        files = self.files(mod)
        self.assertIn("Main.java", files)
        self.assertNotIn("docs/ROADMAP.md", files)
        self.assertEqual("up-to-date", self.merge(up, mod)["status"])

    def test_code_removed_here_and_changed_there_still_stops_the_sync(self):
        up, mod = self.make_repos_with_documents()
        self.put(mod, {"scripts/build.sh": None}, "no build script")
        self.put(up, {"scripts/build.sh": "echo better\n", "README.md": "newer\n"}, "script")
        result = self.merge(up, mod)
        self.assertEqual("conflict", result["status"])
        self.assertEqual("scripts/build.sh", result["files"])

    def test_code_conflicts_stop_the_sync(self):
        up, mod = self.make_repos("mod()\n", "upstream()\n", path="Main.java")
        result = self.merge(up, mod)
        self.assertEqual("conflict", result["status"])
        self.assertEqual("Main.java", result["files"])
        status = subprocess.run(
            ["git", "status", "--porcelain"], cwd=mod, capture_output=True, text=True
        ).stdout
        self.assertEqual("", status.strip(), "an aborted sync leaves the checkout clean")


if __name__ == "__main__":
    unittest.main()
