# Working on the code

This page is for people who want to change the program. To use it, go to the
[front page](../README.md).

## What you need

- JDK 21
- Maven
- Python 3 (for the checks and the packaging scripts)

## Build and start it

```bash
mvn -B -DskipTests package
java -jar target/lizzie-yzy2.5.3-shaded.jar
```

This starts the program without KataGo. The downloads on the front page have KataGo inside. To use a
KataGo that you already have, open **Settings** in the program and add it there.

## Check your change

Java code uses google-java-format. Format it before every commit:

```bash
mvn -B -q com.spotify.fmt:fmt-maven-plugin:format
```

One test class, quickly:

```bash
mvn -B -q -Dfmt.skip=true -Djava.awt.headless=true -Dlizzie.work.dir=/tmp/lizzie-test \
  -Dtest='SomeTest' -Dsurefire.failIfNoSpecifiedTests=false test
```

Everything, the way the pull request checks do it:

```bash
python3 scripts/run_local_ci.py --profile portable --group all
```

The parts of it are `java`, `scripts` and `repository`; each can be run alone with `--group`. On
Windows use `--profile windows`.

To run the Java tests about twice as fast, give each class its own process:

```bash
mvn -B -Dfmt.skip=true -Djava.awt.headless=true -Dsurefire.forkCount=0.5C -Dsurefire.reuseForks=false test
```

The whole code was formatted once in a single commit. Run
`git config blame.ignoreRevsFile .git-blame-ignore-revs` once so that `git blame` skips it.

On a Windows test computer whose Chinese input method is switched on, the test that types letters
with real key presses needs `LIZZIE_TEST_ASCII_IME=shift`. It then presses Shift once to switch the
input method to English letters. Leave it unset everywhere else.

## Where things are

| Folder | What is in it |
| --- | --- |
| `src/main/java/featurecat/lizzie/gui` | windows, board, toolbars |
| `src/main/java/featurecat/lizzie/analysis` | talking to KataGo, analysing games |
| `src/main/java/featurecat/lizzie/rules` | the board, the moves, SGF files |
| `src/main/resources/l10n` | all texts, in 8 languages |
| `src/main/resources/assets` | pictures and sounds of the program |
| `theme` | board and stone themes |
| `mobile` | the phone app |
| `scripts` | checks and packaging |
| `docs/readme` | the pictures of the front page and how they are made |

The rules for changes are in [AGENTS.md](../AGENTS.md). What is special about this mod is in
[MOD_NOTES.md](MOD_NOTES.md).

## The downloads

[`downloads.yml`](../.github/workflows/downloads.yml) builds the downloads for Windows, Mac and Linux
once a day when the program changed, and puts them on the
[releases page](https://github.com/PERILTHESKYWING/lizzie-mod/releases/latest). Their names are in
[`scripts/downloads.py`](../scripts/downloads.py). The links on the front page always lead to the
newest ones, so never change a name without changing the links (`scripts/test_downloads.py` checks
it).

| Script | What it does |
| --- | --- |
| `scripts/prepare_bundled_katago.sh` | fetches KataGo and its network |
| `scripts/prepare_bundled_runtime.sh` | makes the small Java that comes with the program |
| `scripts/package_windows_exe.sh` | the Windows downloads |
| `scripts/package_macos_dmg.sh` | the Mac downloads |
| `scripts/package_release.sh` | the Linux downloads |
| `scripts/try_mac_download.sh` | opens a Mac download on a real Mac, as a person would |
