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
2. **Follow every one of them**, in every step. They come **before the defaults** in this guide. **When this guide and the owner's instructions conflict, always follow the owner's instructions** (owner's ruling, 2026-11-30). That means their User's instructions, the project's own instructions and creation style, and what they tell you in the conversation, over anything in this folder. The guide's protective rules (posting, deleting, credentials, git) are the owner's own rules too ("Never post or delete without me", "Never handle my passwords"), so they hold until the owner allows that exact thing. (The safety rules in [rules.md](rules.md): never handle credentials; never post, delete or use git unless the owner asks or an instruction gives that exact permission.)
3. When one is unclear, or clashes with what you were asked, **ask the owner** instead of guessing.
4. Instructions that are off aren't in the file: ignore them.

## Changing them (only when the owner asks)

`POST /api/instructions {title, text, group?, enabled?, by?, project?}` adds one (`project`: a project's own) (`group`: a topic such as "Language & voice", "Tools & models", "Pictures & media", "Scripts & style", "Projects & videos", "Posting & safety", "Other", or one of the owner's own from `/state` → `instruction_topics`); `POST /api/instructions/<id> {…}` changes one (e.g. `{enabled: false}`); `DELETE /api/instructions/<id>`. Topics: `POST /instructions/topics {name}`, `…/topics/rename {from, to}`, `…/topics/remove {name}` (its cards move to "Other").

**Suggesting one:** add it with `by` set to your name (e.g. `"Claude"`) and `enabled: false` unless the owner asked you to turn it on, and tell the owner. For a new owner with no instructions yet, offer a few from [sample-user-instructions.md](sample-user-instructions.md): they pick the ones they want.

## Creation style: where skills are kept (2026-11-30)

Besides rules, the owner keeps **creation styles** (User's instructions → Creation style): ways to make things, written like skills, under headers (Visual style, Character design, Colour & light, Places & backgrounds, Camera & framing, Animation & motion, Narration & tone, Story & script, Music & sound, Pacing & editing, Text & captions, Thumbnails & covers, and the owner's own). A style has no on/off; **a project picks at most one per header**, and you follow its picks for everything you make for that project: scripts, image prompts, characters, places, scenes, music, thumbnails.

- **Where:** a project's picks, with each style's full text, are under **## Creation style** in `user-data/work/project-instructions/<project id>.md`. The whole library is `user-data/work/creation-styles.md` (read a style there when the owner names one).
- **Order:** the agents guide's safety rules, then the owner's instructions (the project's win for that project), then its creation style, then the guide's defaults. A header with no pick: choose what fits.
- **API (only when the owner asks):** `GET /api/styles`; `POST /api/styles {header, title, text, by?}` (`by`: your name when you suggest one); `POST /api/styles/<id>`; `DELETE /api/styles/<id>`; `POST /api/styles/headers {name}`; a project's picks: `POST /api/projects {id, styles: {header: style id}}`. Samples: `GET /api/styles/samples` (`agents/sample-creation-styles.md`).

### Saving a skill

The owner's word for a reusable way of making something is often **skill**. In Pixel Studios, **a skill is a Creation style card**:

- **When:** the owner says "save this as a skill / style", "remember to draw them like this", "always narrate like that for this series"; or, while working, you settle a way of making something that will be wanted again (a character design, a colour look, a walk cycle's feel, a pacing rule).
- **Which header:** the one it's about (Visual style, Character design, Colour & light, Places & backgrounds, Camera & framing, Animation & motion, Narration & tone, Story & script, Music & sound, Pacing & editing, Text & captions, Thumbnails & covers). If none fits, make one with `POST /api/styles/headers {name}` (only when the owner agrees).
- **How to write it:** like a skill: what it looks or sounds like, the exact choices (colours as hex, sizes, speeds, words to use), what to do and what never to do, short enough to follow every time. Title: a short name the owner will recognise ("Cork wall history look", "Dadaji's voice").
- **Save:** `POST /api/styles {header, title, text, by: "<your name>"}`. Then, if it's for a project, pick it there: `POST /api/projects {id, styles: {...its picks, "<header>": "<new id>"}}` (keep its other picks). Tell the owner what you saved and where.
- **Skills from outside (owner's ruling, 2026-11-30, repeated 2026-12-01):** when the owner asks you to take something from a skill (a downloaded skill folder, one on GitHub or a skills site, a tutorial), or you need a skill you don't have and look for one online: (1) look on GitHub first, then skill sites; (2) show the owner what you found (name, link, licence, stars, what it covers and what it lacks) and **get their approval before using it**; (3) write what you take from it as a Creation style card in the right header, with its source and licence at the end, in your own words (never paste the skill's text). **Never install or save it as a skill of your own** (no `~/.claude/skills`, no plugin), and never keep a copy in the project. Later, refer to and update the card, not the skill. A card written this way at the owner's request has no length limit: put in every step needed to do the thing from scratch.
- **Not a skill:** a rule ("never post without me", "Hinglish by default") is a **user instruction** (`POST /api/instructions`); a picture or a drawn component is an **image** (save components on their own, see [media.md](media.md)); a template is a **template**.
- **Before writing a new one,** read `user-data/work/creation-styles.md`: change an existing style (`POST /api/styles/<id>`) rather than making a near copy, unless the owner wants both.
- **Only the video's or project's own (2026-12-01):** the owner's card "Scenes only use the video's and project's own" (Projects & videos) says a scene may only use the video's or project's pictures, background videos and ready elements; add them to the video first (see [video-json.md](video-json.md)).
- **In a project document** (`pixel-studios-project`, see [video-json.md](video-json.md)): `project.styles: {header: "<title of one of the owner's styles>" | {title, text}}`; one given as `{title, text}` that the owner doesn't have yet is made as a card when the project is imported.

**Guides (2026-12-01):** besides the owner's rules (user-instructions.md) and a project's Creation style picks, the owner keeps **Guides**: how-to knowledge for every project. user-instructions.md ends with their list (title, id, "read it when…"); when your task matches one, read its full text in user-data/work/guides.md (under its title) and follow it. Write a new one with `POST /api/guides {title, group?, when, text}` (topics: Characters & rigs, Animals & things, Places & scenes, Movement & timing, Story writing, Dialogue & narration writing, Other) when you've worked out how to do something every project will need again; don't put such how-tos into a Creation style (a project picks only one style per header, so the rest never reach it). **Improve them as you go (the owner asked for this):** when a guide turns out wrong, out of date or missing something that would have made your task go better (a step that didn't work, a number that was off, a check you had to work out yourself), update it yourself with `POST /api/guides/<id> {text, when?}`: fix or add to it, keep its title and topic, don't remove what still holds, and say in your reply which guide you changed and why.
