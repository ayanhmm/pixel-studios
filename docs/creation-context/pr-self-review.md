# How a pull request is reviewed (self-review)

The recipe used for the 2026-12-15 reviews of PRs #1 to #10. Follow it for any PR, merged or open. A review is a numbered list of changes required, each checked in the code; it changes no code unless the owner says "fix them".

## 1. Read first
- `rules.md` (the owner's rules), `architecture.md` (layers and files), `status.md` and the dated rows of `history.md` and `features.md` for the PR's topic. The PR's own description lists its claims: check every one.
- Fetch the PR's diff (`https://patch-diff.githubusercontent.com/raw/<owner>/<repo>/pull/<n>.diff`) and its description (`https://api.github.com/repos/<owner>/<repo>/pulls/<n>`). Read the whole diff, then the surrounding code, callers and other add-ons, not just the changed lines. Compare against the current `master`: it may already hold later changes.
- Merged PRs: the real folder equals `master`, so review it there. Open PRs: review the diff against `master` and name the files and hunks that will conflict.

## 2. What to check
- **Correctness:** edge cases (empty, odd, Hindi/Devanagari text, very long input, missing files), races and locks, threads and interrupts, off-by-one timing, errors shown to the user, status codes and messages.
- **Regressions:** what the changed code's callers, other add-ons, the 2D and 3D renderers, imports, exports and old saved videos now do. A changed default changes every saved video: say so.
- **Security:** paths and traversal, downloads (redirects, private and non-public addresses, size limits), key and token files owner-only from creation, input validation.
- **Rules** (enforced by the `layout_guard` test): layers web → api → service → dao → store; package = folder; a README in each code folder; files at most 500 lines; no two features using each other; **add-ons stay independent** (see `rules.md`): one never requires or imports another's code, folder or ids, and works when another is absent; user data only in `user-data` folders; config in `resources/configs`; no personal names, accounts or absolute `/Users/` paths in a public repo.
- **Tests:** each fix has a test that fails on the old code (say when it is a race that can't be tested); new test files get into the test map (`src/test/test-map/`) through GitHub's map job on the PR: don't rebuild it or run the whole suite yourself (the owner, 2026-12-16); GitHub's run on the PR is the test run. A quick run of the PR's own groups is fine. Later pushes rerun only the groups that failed plus what the push changed (2026-12-17); before merging, start one full run by hand (`gh workflow run tests.yml --ref <branch> -f pr=<n> -f full=true`, see `testing-and-running.md`, "On GitHub") and merge only when it passes.
- **Docs:** READMEs ("Depends on / Used by"), the user guide in `docs/guide/`, the agents' guide, `features.md` and `status.md` kept in step; stale text and links.
- **Verify every finding** in the code before reporting it; drop the ones that don't survive. Do not run tests the owner said are already done.

## 3. How to run it
- Parallel readers, one per PR or per theme, read-only, each told the rules above, the diff path and to report under a word limit. A fresh reader is not anchored on the author's own view.
- Merged PRs the owner wants checked "on the UI": a throwaway studio on a scratch copy without `user-data` (see `testing-and-running.md`), never the live studio on port 8765.

## 4. The report
A numbered list per PR: severity (high, medium, low), `file:line` (say whether in the PR's version or on `master`), what is wrong, a failure scenario, the fix. Split into **must change before merging** and **nice to have**; say plainly when a PR is fine. Name the PRs reviewed and whether each was merged or open.

## 5. Posting
Post each PR's findings as one comment on that PR (the owner asks for this). With no `gh` or token, use the browser: open the PR, fill the comment box, press Comment, and confirm through the public API (`/repos/<owner>/<repo>/issues/<n>/comments`). Write "the owner", not a name, in comments and docs. Never post secrets, local paths or user data.
