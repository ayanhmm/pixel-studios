# Auto-pilot: starter workflows

Workflows that come with the studio (2026-12-19), one JSON file each, in the shape `WorkflowValidator` saves. The Workflows page lists them with a *starter* badge; they can't be changed or deleted, only copied (the copy is the owner's own, in `user-data/autopilot/workflows/`).

- `make-a-video.json` (updated 2026-12-24): Plan → Make cards (checks pictures with look_at_picture; characters must be rigged cut-outs; two failed drawings then stop) → Write (talks on narrated scenes, one video per story, last scene never blank) → Review (looks at the cards) → *Passed?* → Build and check (waits for the owner's OK; check_built_video + review_video) → *Good?* → Hand over. Review and the post-build check can each send the draft back to Write twice.
- `debug-a-chat-or-run.json` (2026-12-21): Investigate (looks into one chat or workflow run, by id or name, with the debugging tools) → *Found a problem?* → Raise the issue (raise_issue asks the owner first) or All clear.
- `make-a-short-from-an-idea.json` (2026-12-21, cards step added 2026-12-24): Pick the idea → Make cards → Write the short → Music and sounds → Build it (waits for the owner's OK; also review_video). The starters name no guide ids (those live in the owner's data); steps say to read the casting guide if the owner has it.
- `tidy-new-pictures.json` (2026-12-21): Find them → Name, tag and describe (changes only those pictures' details).
