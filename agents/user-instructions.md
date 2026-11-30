# User's instructions: read them before every task

Part of the Pixel Studios guide for AI agents ([main.md](main.md)).

## What they are

The owner's own rules for AI agents: how they like scripts written, projects set up, pictures chosen, voices made and videos finished (for example "Hinglish by default", "reuse images before getting new ones", "never post without me"). The owner writes them as cards in the studio (**Concepts → User's instructions**), grouped by topic, and turns each one on or off. **Only the ones that are on count.**

## Where they are

- **`user-data/work/user-instructions.md`**: every instruction that's on, grouped by topic, as one Markdown file. The studio rewrites it after every change, so it's always current, and it can be read even when the studio isn't running. **Read this file.**
- `GET /api/instructions` → `enabled_text` is the same text (and `instructions`: every card, on and off, with `id, title, text, group, enabled, by, created, updated`).
- The cards themselves are `user-data/work/instructions/<id>.json` (one per card). Don't edit them by hand; use the API.
- **A project's own instructions** (2026-11-30): cards with `project: <project id>` (the project page's **User instructions** tab). The studio keeps **`user-data/work/project-instructions/<project id>.md`** with the ones that are on (`GET /api/instructions?project=<id>` → `enabled_text`, `file`). They aren't in `user-instructions.md`.

## What you must do

1. **Read `user-data/work/user-instructions.md` at the start of every task**, whatever the task (a script, a picture, a fix to one scene), and again if the owner says they changed it. **When the task is about a project or one of its videos, also read `user-data/work/project-instructions/<project id>.md`** if it exists: for that project, its rules win where the two differ.
2. **Follow every one of them**, in every step. They come **before the defaults** in this guide, but **never above the safety rules** in [rules.md](rules.md) (never handle credentials; never post, delete or use git unless the owner asks or an instruction gives that exact permission).
3. When one is unclear, or clashes with what you were asked, **ask the owner** instead of guessing.
4. Instructions that are off aren't in the file: ignore them.

## Changing them (only when the owner asks)

`POST /api/instructions {title, text, group?, enabled?, by?, project?}` adds one (`project`: a project's own) (`group`: a topic such as "Language & voice", "Tools & models", "Pictures & media", "Scripts & style", "Projects & videos", "Posting & safety", "Other", or one of the owner's own from `/state` → `instruction_topics`); `POST /api/instructions/<id> {…}` changes one (e.g. `{enabled: false}`); `DELETE /api/instructions/<id>`. Topics: `POST /instructions/topics {name}`, `…/topics/rename {from, to}`, `…/topics/remove {name}` (its cards move to "Other").

**Suggesting one:** add it with `by` set to your name (e.g. `"Claude"`) and `enabled: false` unless the owner asked you to turn it on, and tell the owner. For a new owner with no instructions yet, offer a few from [sample-user-instructions.md](sample-user-instructions.md): they pick the ones they want.
