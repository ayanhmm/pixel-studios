# Auto-pilot: starter workflows

Workflows that come with the studio (2026-12-19), one JSON file each, in the shape `WorkflowValidator` saves. The Workflows page lists them with a *starter* badge; they can't be changed or deleted, only copied (the copy is the owner's own, in `user-data/autopilot/workflows/`).

- `make-a-video.json`: Plan → Make cards → Write → Review → *Passed?* → Build and check (waits for the owner's OK). Review can send the draft back to Write twice.
- `debug-a-chat-or-run.json` (2026-12-21): Investigate (looks into one chat or workflow run, by id or name, with the debugging tools) → *Found a problem?* → Raise the issue (raise_issue asks the owner first) or All clear.
- `make-a-short-from-an-idea.json` (2026-12-21): Pick the idea → Write the short → Music and sounds → Build it (waits for the owner's OK).
- `tidy-new-pictures.json` (2026-12-21): Find them → Name, tag and describe (changes only those pictures' details).
