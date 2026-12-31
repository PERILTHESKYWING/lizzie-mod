import datetime
import importlib.util
import io
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import unittest
from contextlib import redirect_stdout
from pathlib import Path
from unittest import mock

ROOT = Path(__file__).resolve().parents[1]
SPEC = importlib.util.spec_from_file_location("downloads", ROOT / "scripts" / "downloads.py")
downloads = importlib.util.module_from_spec(SPEC)
sys.modules[SPEC.name] = downloads
SPEC.loader.exec_module(downloads)

REPO = "PERILTHESKYWING/lizzie-mod"
NAMES = [d.name for d in downloads.DOWNLOADS]


NEW = downloads.Made("new", "2026-12-31")
OLD = downloads.Made("old", "2026-12-29")
MACS = ["LizzieYzy-Mac-Apple-Chip.dmg", "LizzieYzy-Mac-Intel-Chip.dmg"]


def release(tag, published, names=NAMES, draft=False, commit="abc", body=""):
    return {
        "body": body,
        "tag_name": tag,
        "published_at": published,
        "draft": draft,
        "target_commitish": commit,
        "assets": [{"id": i, "name": n} for i, n in enumerate(names)],
    }


class FrontPageTest(unittest.TestCase):
    """The buttons on the front page lead to files that exist."""

    PAGES = sorted(ROOT.glob("README*.md"))

    def test_every_download_is_on_every_front_page(self):
        self.assertTrue(self.PAGES)
        for page in self.PAGES:
            text = page.read_text(encoding="utf-8")
            for download in downloads.DOWNLOADS:
                with self.subTest(page=page.name, download=download.name):
                    self.assertTrue(downloads.link(REPO, download) in text, "no link")

    def test_front_pages_link_to_no_other_file_of_a_release(self):
        known = {downloads.link(REPO, d) for d in downloads.DOWNLOADS}
        for page in self.PAGES:
            text = page.read_text(encoding="utf-8")
            for url in re.findall(r"https://[^\s\"')>]*/releases/[^\s\"')>]*download/[^\s\"')>]*", text):
                with self.subTest(page=page.name):
                    self.assertIn(url, known)


def app_changed_since(*commits):
    return mock.patch.object(
        downloads, "changed_since", lambda c: ["src/main/java/A.java"] if c in commits else ["README.md"]
    )


class PlanTest(unittest.TestCase):
    def plan(self, published, changed, force=False):
        with (
            mock.patch.object(downloads, "gh_json", return_value=published),
            mock.patch.object(downloads, "changed_since", return_value=changed),
            mock.patch.dict(os.environ, {"GITHUB_OUTPUT": ""}),
        ):
            return downloads.plan(REPO, force)

    def test_builds_when_there_is_no_download_yet(self):
        update = release("mod-latest", "2026-12-29T00:00:00Z")
        self.assertEqual("true", self.plan([update], [])["build"], "the app's update is no download")

    def test_builds_only_when_the_app_changed(self):
        published = [release("lizzie-2026-12-28", "2026-12-28T00:00:00Z")]
        self.assertEqual("false", self.plan(published, ["README.md", "docs/a.md", "mobile/x.js"])["build"])
        self.assertEqual("true", self.plan(published, ["README.md", "src/main/java/A.java"])["build"])
        self.assertEqual("true", self.plan(published, None)["build"], "the old commit is unknown")
        self.assertEqual("true", self.plan(published, [], force=True)["build"])

    def test_builds_again_when_a_file_is_missing(self):
        published = [release("lizzie-2026-12-28", "2026-12-28T00:00:00Z", NAMES[1:])]
        self.assertEqual("true", self.plan(published, [])["build"])

    def test_a_first_run_packs_everything(self):
        planned = self.plan([], None)
        self.assertEqual(["windows", "mac-apple", "mac-intel", "linux"], json.loads(planned["parts"]))
        self.assertEqual(["apple", "intel"], json.loads(planned["macs"]))

    def test_later_runs_pack_only_what_is_still_missing(self):
        files = {n: OLD if n in MACS else NEW for n in NAMES}
        with app_changed_since("old"):
            self.assertEqual(["mac-apple", "mac-intel"], downloads.parts_to_pack(files, "2026-12-31"))
            self.assertEqual([], downloads.parts_to_pack({**files, **dict.fromkeys(MACS, NEW)}, "2026-12-31"))

    def test_a_part_is_packed_once_a_day(self):
        files = dict.fromkeys(NAMES, NEW)
        with app_changed_since("new"):
            self.assertEqual([], downloads.parts_to_pack(files, "2026-12-31"))
            self.assertEqual(4, len(downloads.parts_to_pack(files, "2027-01-01")))

    def test_nothing_to_pack_is_nothing_for_the_jobs(self):
        planned = self.plan([release("lizzie-2026-12-28", "2026-12-28T00:00:00Z")], [])
        self.assertEqual(("false", "[]", "[]"), (planned["build"], planned["parts"], planned["macs"]))

    def test_a_download_that_waits_for_days_is_late(self):
        files = {n: OLD if n in MACS else NEW for n in NAMES}
        day = datetime.date(2027, 1, 4)
        with app_changed_since("old"), mock.patch.object(downloads, "waiting_since") as since:
            since.return_value = "2027-01-01"
            self.assertEqual([], downloads.late(files, day))
            since.return_value = "2026-12-31"
            self.assertEqual(MACS, downloads.late(files, day))
        with app_changed_since():
            self.assertEqual([], downloads.late(files, day), "the app did not change")

    def test_the_wait_starts_with_the_first_change_on_main(self):
        with tempfile.TemporaryDirectory() as d:
            def git(*args, day="2026-12-01"):
                date = f"{day}T12:00:00Z"
                who = {f"GIT_{w}_{k}": v for w in ("AUTHOR", "COMMITTER")
                       for k, v in (("NAME", "a"), ("EMAIL", "a@b"), ("DATE", date))}
                env = {**os.environ, **who}
                return subprocess.check_output(["git", *args], cwd=d, env=env, text=True).strip()

            git("init", "-q", "-b", "main")
            git("commit", "-q", "--allow-empty", "-m", "packed")
            packed = git("rev-parse", "HEAD")
            git("checkout", "-q", "-b", "work")
            git("commit", "-q", "--allow-empty", "-m", "written early", day="2026-12-02")
            git("checkout", "-q", "main")
            git("merge", "-q", "--no-ff", "-m", "merged late", "work", day="2026-12-20")
            git("commit", "-q", "--allow-empty", "-m", "next", day="2026-12-22")
            real = subprocess.run
            with mock.patch.object(downloads.subprocess, "run", lambda *a, **k: real(*a, **k, cwd=d)):
                self.assertEqual("2026-12-20", downloads.waiting_since(packed))

    def test_a_second_download_of_a_day_gets_a_number(self):
        day = datetime.date(2026, 12, 29)
        self.assertEqual(("lizzie-2026-12-29", 1), downloads.next_tag(day, []))
        self.assertEqual(("lizzie-2026-12-29.2", 2), downloads.next_tag(day, ["lizzie-2026-12-29"]))

    def test_the_version_is_one_the_packaging_scripts_take(self):
        self.assertRegex(self.plan([], None)["version"], r"^next-\d{4}-\d{2}-\d{2}\.[1-9]\d?$")

    def test_only_replaced_downloads_are_old(self):
        published = [
            release("mod-latest", "2026-12-01T00:00:00Z"),
            release("lizzie-2026-12-26", "2026-12-26T00:00:00Z"),
            release("lizzie-2026-12-28", "2026-12-28T00:00:00Z"),
            release("lizzie-2026-12-27", "2026-12-27T00:00:00Z"),
            release("lizzie-2026-12-29", "2026-12-29T00:00:00Z", draft=True),
        ]
        out = io.StringIO()
        with mock.patch.object(downloads, "gh_json", return_value=published), redirect_stdout(out):
            downloads.main(["old", "--repo", REPO])
        self.assertEqual("lizzie-2026-12-26\n", out.getvalue())


class CollectTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.packed, self.ready = Path(folder.name, "packed"), Path(folder.name, "ready")

    def pack(self, *parts):
        for download in downloads.DOWNLOADS:
            if download.part in parts:
                folder = self.packed / f"download-{download.part}"
                folder.mkdir(parents=True, exist_ok=True)
                (folder / f"2026-12-29-{download.built}").write_text("new " + download.name)

    def prepare(self, *published):
        """The text of the release that is made next to the published ones."""
        def gh(command, stdout, **_):
            stdout.write(f"file {command[2].rsplit('/', 1)[1]}".encode())

        with (
            mock.patch.object(downloads, "gh_json", return_value=list(published)),
            mock.patch.object(downloads.subprocess, "run", side_effect=gh),
            app_changed_since("old"),
        ):
            return downloads.prepare(REPO, self.packed, self.ready, NEW)

    def test_packages_get_their_public_names(self):
        self.pack("windows", "mac-apple", "mac-intel", "linux")
        text = self.prepare()
        self.assertEqual(sorted(NAMES), sorted(p.name for p in self.ready.iterdir()))
        for name in NAMES:
            self.assertEqual("new " + name, (self.ready / name).read_text())
        self.assertNotIn("Not new", text)

    def test_without_a_mac_the_others_come_out_next_to_the_last_mac_file(self):
        """2026-12-29: GitHub had no Mac for the job, and nobody got a new download."""
        self.pack("windows", "mac-intel", "linux")
        before = release("lizzie-2026-12-29", "2026-12-29T13:30:00Z", commit="old")
        text = self.prepare(before)
        mac = MACS[0]
        for name in NAMES:
            expected = f"file {NAMES.index(name)}" if name == mac else "new " + name
            self.assertEqual(expected, (self.ready / name).read_text())
        self.assertIn(f"Not new today: {mac}. ", text)
        with app_changed_since("old"):
            after = release("lizzie-2026-12-31", "2026-12-31T02:00:00Z", commit="new", body=text)
            files = downloads.made(after)
            self.assertEqual({**dict.fromkeys(NAMES, NEW), mac: OLD}, files)
            self.assertEqual(["mac-apple"], downloads.parts_to_pack(files, "2026-12-31"))

    def test_a_file_that_is_taken_over_twice_keeps_its_day(self):
        self.pack("windows")
        files = {n: OLD if n in MACS else NEW for n in NAMES}
        with app_changed_since("old"):
            body = downloads.notes(REPO, files).replace("\n", "\r\n")
        text = self.prepare(release("lizzie-2026-12-30", "2026-12-30T00:00:00Z", commit="x", body=body))
        self.assertIn(f"Not new today: {', '.join(MACS)}. ", text)

    def test_without_a_new_package_there_is_no_release(self):
        self.assertIsNone(self.prepare(release("lizzie-2026-12-29", "2026-12-29T13:30:00Z")))

    def test_a_missing_package_without_an_earlier_one_stops_it(self):
        self.pack("windows")
        with self.assertRaises(SystemExit):
            self.prepare()

    def test_a_package_that_its_job_forgot_stops_it(self):
        self.pack("windows", "linux", "mac-apple", "mac-intel")
        next(self.packed.glob("download-windows/*opencl*")).unlink()
        with self.assertRaises(SystemExit):
            self.prepare(release("lizzie-2026-12-29", "2026-12-29T13:30:00Z"))

    def test_the_jobs_pack_the_parts_that_are_planned(self):
        jobs = (ROOT / ".github/workflows/downloads.yml").read_text(encoding="utf-8")
        for part in downloads.PARTS.values():
            self.assertTrue(f"parts), '{part}')" in jobs or part.startswith("mac-"), part)

    def test_the_packaging_scripts_still_give_these_names(self):
        scripts = "".join(
            (ROOT / "scripts" / name).read_text(encoding="utf-8")
            for name in ("package_windows_exe.sh", "package_macos_dmg.sh", "package_release.sh")
        )
        for part in ("portable.zip", ".${PACKAGE_FLAVOR}.dmg", "mac-apple-silicon", "mac-intel", "linux64"):
            self.assertIn(part, scripts)


@unittest.skipIf(os.name == "nt", "a shell script for the packaging machines")
class CpuNetworkTest(unittest.TestCase):
    """Packages that run on the processor get the network that is quick there."""

    def pack(self, backend, fetched=True):
        """The network and the VERSION.txt of a package made with this backend."""
        with tempfile.TemporaryDirectory(prefix="cpu network ") as d:
            root, app = Path(d, "repo"), Path(d, "app")
            for folder in (root / "scripts", root / "weights", app / "weights", app / "engines/katago"):
                folder.mkdir(parents=True)
            script = shutil.copy(ROOT / "scripts" / "cpu_network.sh", root / "scripts")
            if fetched:
                (root / "weights/cpu.bin.gz").write_text("quick")
            (app / "weights/default.bin.gz").write_text("large")
            version = app / "engines/katago/VERSION.txt"
            version.write_text("KataGo release: v1\nModel source: large.bin.gz\nModel size: 9\nPrepared at: now\n")
            subprocess.run(
                ["bash", "-euc", 'source "$1"; use_cpu_network "$2" "$3"', "-", script, app, backend],
                check=True,
            )
            return (app / "weights/default.bin.gz").read_text(), version.read_text()

    def test_only_packages_for_the_processor_get_it(self):
        network, version = self.pack("cpu")
        self.assertEqual("quick", network)
        self.assertIn("KataGo release: v1\n", version)
        self.assertRegex(version, r"Model source: kata1-b18.*\n")
        self.assertIn("Model size: 5\n", version)
        self.assertNotIn("large.bin.gz", version)
        for backend in ("opencl", "nvidia"):
            self.assertEqual("large", self.pack(backend)[0])

    def test_without_it_the_package_keeps_its_network(self):
        self.assertEqual("large", self.pack("cpu", fetched=False)[0])

    def test_both_packaging_scripts_use_it(self):
        for name in ("package_windows_exe.sh", "package_release.sh"):
            text = (ROOT / "scripts" / name).read_text(encoding="utf-8")
            self.assertIn("scripts/cpu_network.sh", text)
            self.assertIn("use_cpu_network ", text)


class NotesTest(unittest.TestCase):
    def test_the_release_says_which_file_is_for_whom(self):
        with app_changed_since():
            text = downloads.notes(REPO, dict.fromkeys(NAMES, NEW))
        for download in downloads.DOWNLOADS:
            self.assertIn(downloads.link(REPO, download), text)


if __name__ == "__main__":
    unittest.main()
