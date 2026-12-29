import datetime
import importlib.util
import io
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


def release(tag, published, names=NAMES, draft=False, commit="abc"):
    return {
        "tag_name": tag,
        "published_at": published,
        "draft": draft,
        "target_commitish": commit,
        "assets": [{"name": n} for n in names],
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
    def test_packages_get_their_public_names(self):
        with tempfile.TemporaryDirectory() as d:
            packed, ready = Path(d, "packed"), Path(d, "ready")
            for i, download in enumerate(downloads.DOWNLOADS):
                folder = packed / f"part-{i % 3}"
                folder.mkdir(parents=True, exist_ok=True)
                (folder / f"2026-12-29-{download.built}").write_text(download.name)
            downloads.collect(packed, ready)
            self.assertEqual(sorted(NAMES), sorted(p.name for p in ready.iterdir()))
            for name in NAMES:
                self.assertEqual(name, (ready / name).read_text())

    def test_a_missing_package_stops_it(self):
        with tempfile.TemporaryDirectory() as d:
            with self.assertRaises(SystemExit):
                downloads.collect(Path(d), Path(d, "ready"))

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
        text = downloads.notes(REPO, "abc")
        for download in downloads.DOWNLOADS:
            self.assertIn(downloads.link(REPO, download), text)


if __name__ == "__main__":
    unittest.main()
