# Changelog entries waiting to be merged

A pull request with a user-visible change adds its CHANGELOG entry here instead of editing
`CHANGELOG.md`: one new file named after the branch (the part after `claude/`, for example
`project-thread-ab12cd.md`), holding the entry exactly as it should appear under `## Unreleased`:

```markdown
- What changed, written for the person using LizzieYzy.
```

After the PR merges, `.github/workflows/keep-prs-mergeable.yml` moves the entry to the top of
`## Unreleased` in `CHANGELOG.md` and deletes the file. Because every PR adds a file of its own, two
PRs never conflict over the changelog.
