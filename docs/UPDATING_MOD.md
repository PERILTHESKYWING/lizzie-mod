# How updates work

How to install it the first time is on the [front page](../README.md#download).

## Updates (minutes, no reinstall)

Every push to `main` runs **Publish mod update**, which builds only the program file (a few
minutes) and publishes it on the `mod-latest` release with its SHA-256 and size. The full downloads
of the front page are packed once a day by the **Downloads** workflow, only when the program changed.

In LizzieYzy: **Help → Update LizzieYzy (mod)…**

- It compares the published build with the one running and asks before downloading.
- The download is checked (size and SHA-256) before anything is replaced.
- On Windows the new build is saved next to the old one as `app\lizzie-mod-<commit>.jar`, and the
  launcher file `app\LizzieYzy Next*.cfg` is pointed at it (the previous one is kept as `.cfg.bak`).
  Nothing in use is replaced, so the next start always uses the new build. **Restart now** restarts
  for you.
- After the restart LizzieYzy tells you whether the update took effect.
- The previous version stays on disk; when you are up to date, the same menu item offers **Restore
  previous version**. Elsewhere (macOS, Linux) the old file is kept as `.bak`.

Engines, networks, settings, the opening database and your games are not touched by an update.
A new download from the front page is only needed when the packaged parts change (Java, KataGo).

The updater trusts this repository's GitHub releases over HTTPS; the checksum protects against
broken downloads, not against someone who controls the repository.

## Staying in sync with the original project

This mod is its own repository, started from `wimi321/lizzieyzy-next`. Once a day the **Sync
original project** workflow (`.github/workflows/sync-upstream.yml`) merges the original's new
changes:

- The front page, the list of changes and the guides here are the mod's own: the original's papers and
  pictures are left out.
- Conflicts that are known to be harmless (translation lines and line budgets added next to each
  other) are resolved automatically; anything else stops the sync.
- The merged code runs the same Linux and Windows Java test suites as CI. Only when they pass does
  it reach `main`, and a new mod build is published, ready for **Help → Update LizzieYzy (mod)…**.
- If the merge conflicts, changes workflow files (the workflow's token may not push those) or the
  tests fail, `main` is left alone and an issue titled *Syncing the original project needs a look*
  explains what happened.

You can also start it any time from the repository's **Actions** tab (**Sync original project →
Run workflow**).
