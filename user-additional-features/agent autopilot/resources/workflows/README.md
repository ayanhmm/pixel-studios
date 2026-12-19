# Auto-pilot: starter workflows

Workflows that come with the studio (2026-12-19), one JSON file each, in the shape `WorkflowValidator` saves. The Workflows page lists them with a *starter* badge; they can't be changed or deleted, only copied (the copy is the owner's own, in `user-data/autopilot/workflows/`).

- `make-a-video.json`: Plan → Make cards → Write → Review → *Passed?* → Build and check (waits for the owner's OK). Review can send the draft back to Write twice.
