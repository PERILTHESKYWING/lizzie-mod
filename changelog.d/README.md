# Changelog entries waiting to be merged

A pull request with a user-visible change adds its CHANGELOG entry here instead of editing
`CHANGELOG.md`: **one new file per PR**, named after the branch (the part after `claude/`) plus a
short topic, for example `project-thread-ab12cd-fox-handicap.md`. It holds the entry exactly as it
should appear under `## Unreleased`:

```markdown
- What changed, written for the person using LizzieYzy.
```

After the PR merges, `.github/workflows/keep-prs-mergeable.yml` moves the entry to the top of
`## Unreleased` in `CHANGELOG.md` and deletes the file. Because every PR adds a file of its own, two
PRs never conflict over the changelog.

- Branches get reused for later PRs: never edit or re-add a file from an earlier PR, add a new one.
- To correct an entry that is already in `CHANGELOG.md`, edit that line there.
