# Your instructions and the Idea Board

## User's instructions: your own rules for AI agents

> **Needs the *agent autopilot* add-on** (`user-additional-features/agent autopilot/`). Without it, this page says **"Agent autopilot cannot connect"**, with what an agent can do with it (write scripts, make and change videos and projects, look after the library, plan, render, publish when asked) and **Ask the administrator**; what you saved stays in `user-data/`. A project's **User instructions** tab and the buttons that copy a message for an agent say the same.

It has two tabs (2026-11-30): **🧭 Global Instructions** (the rules below, each on or off) and **🎨 Creation style** (styles a project picks from; see the end of this section).

**Resources → Concepts → User's instructions** keeps your own custom instructions for AI agents (Claude Code or any other) that you connect to the studio: how you like scripts written, projects set up and videos made. They're **cards**, grouped by topic (Language & voice, Tools & models, Pictures & media, Scripts & style, Projects & videos, Posting & safety, Other, and your own), like the Idea Board. Every topic starts closed: click one to open it.

- **The menu on the left** (2026-12-26) lists the topics with how many cards each has; **All** is first. Press one to see only its cards. Creation style, Guides, the Idea Board, AI Scripts and Watermarks are laid out the same way.
- **Your own topics** work like folders: **＋ New topic**, the last button of the menu on the left (2026-12-27), makes one, for example *Mythology videos* or *Thumbnails*; it shows even while empty. Press a topic of yours in the menu on the left; above its cards are **＋** (a new instruction in it), **✎** rename (its instructions follow) and **✕** remove (its instructions move to *Other*; nothing is deleted). In an instruction's **Topic** list, **＋ New topic…** makes one on the spot.

- **Create** (2026-12-18: one button, like Library → Images) opens the card form (2026-12-25: the "From samples" tab is gone). The sample instructions and the 27 sample creation styles are **Studio packs** now: Workshop → Studio packs → *Making videos: working with Auto-pilot agents* and *Making videos: starter creation styles* (and the others): add a pack to get its cards as your own. The old sample files stay in `agent autopilot/agents/` as the agents' reference.
- **Turn a card on or off** with its switch: on, agents follow it; off, they ignore it (it stays, dimmed, for later).
- **Create → Write your own instruction** adds a card: a title, the instruction in plain words (one rule per card is easiest to turn on and off), its topic, and whether it's on. Click a card to edit it; its **⋮** menu duplicates or deletes it. Search, the All / On / Off filter and the sort work as on the Idea Board.
- **How agents get them:** the studio keeps **`user-data/work/user-instructions.md`** up to date with the cards that are on, grouped by topic. The message **＋ → Ask an AI agent** gives an agent (in AI Scripts) and the one in **How to use → For AI agents** both tell it to read that file and follow every rule in it. They come before agents/main.md's defaults but never above its safety rules (passwords, posting, deleting, git).
- **Suggested by Claude:** the studio started with 18 cards written from what you've asked for so far (Hinglish narration by default, local and free tools first, reusing images before getting new ones, free licences only, short 9:16 videos, sourced facts, no posting or deleting without you…). They're all on: turn off what you don't want. Cards an agent suggests say *suggested by* and its name.
- **A project's own instructions** (2026-11-30): a project's page has a **Prompts** tab (called User instructions until 2026-12-19): cards like these, for that project only (for example "Narration in English only for this project"). Agents read them together with yours; where the two differ, the project's wins for that project. They're cards like the others (one file each in `user-data/work/instructions/`, marked with the project) and are kept as **`user-data/work/project-instructions/<project id>.md`**, beside `user-instructions.md`. They don't show in Concepts → User's instructions.

### Creation style: styles kept like skills, picked per project

**User's instructions → 🎨 Creation style** (2026-11-30) is a library of the ways you like videos made, written once and picked per project. It works like Global Instructions (folders of cards, search, ⋮ to edit, duplicate or delete, **Create**), but a style has no on/off: it counts only where a project picks it.

- **Headers** are the folders: Visual style, Character design, Colour & light, Places & backgrounds, Camera & framing, Animation & motion, Narration & tone, Story & script, Music & sound, Pacing & editing, Text & captions, Thumbnails & covers. **＋ New header**, the last button of the menu on the left, adds your own (for example *Lettering*); yours can be renamed (projects' picks follow) or removed once empty.
- **A style** is a title and how it's done, written like a skill: what it looks or sounds like, what to do and what never to do (as long as it needs: no length limit since 2026-12-01; the same for User's instructions). About 30 to start from are in the Studio pack *Making videos: starter creation styles* (Workshop → Studio packs; before 2026-12-25 they were a "From samples" tab).
- **A project picks them** on its page → **Prompts → 🎨 Creation style**: one style per header, or *None: the agent chooses*; **＋** beside a header writes a new style for it. Saved at once.
- **Skills are saved here:** ask an AI agent to "save this as a skill" (or it works out a way of making something worth reusing) and it saves it as a style card under the right header (its name shows as *from Claude*), and picks it for the project when it's for one. Rules (do this, never that) stay in Global Instructions; pictures and drawn components are images.
- **How agents get them:** a project's picks, with each style's full text, are in `user-data/work/project-instructions/<project id>.md` (with its own instructions); the whole library is in `user-data/work/creation-styles.md`. Deleting a style takes it off the projects that picked it (it goes to Recently deleted).

## Idea Board

![The Idea Board: cards with their projects, pinned ones first](../../static/guide/idea-board.jpg)

**Idea Board** (just under All generations) is a place for things you might make later.

- **Write an idea** in the box at the top: an optional title, notes (links become clickable), a colour, and optionally the project it's for. **Add pictures** with the button, by **dropping** them on the box, or by **pasting** a screenshot (⌘V). Press **Save idea**. The box keeps what you typed if the page refreshes.
- **Fonts and formatting** in the notes: the bar above the notes has **Font** (Sans-serif, Serif, Typewriter, Monospace, Handwriting, Marker, Display, Rounded, Elegant), **Size** (Small to Giant), **B** bold, **I** italic, **U** underline, **S** strike-through, **A** text colour, **ab** highlight, bullet and numbered lists, **🔗** link, and **Tx** to clear formatting. Select words, then press a button. **With nothing selected, Font and Size change the whole note.** ⌘B, ⌘I and ⌘U work too. Pasted text keeps the words but drops the source's formatting. The fonts are ones built into macOS, so nothing is downloaded.
- **Each idea is a card** showing its pictures (click one to see it large, with ← →), its notes, its project and date. **☆/★ pins** it to the top.
- **Tags** (2026-12-26): an idea has tags, in the **Details** section under its notes with the title, colour and project. The search finds an idea by its tags too.
- **Edit** changes the title, tags, notes, colour, project and pin, adds pictures, gives them captions or removes them.
- **Make a video** creates a **script-only** video in a project you pick: the idea's title becomes the video's title and its notes become the script. You can add clip ideas there too. Nothing is generated until you press **Start making clips** on the video. The card then links to the videos made from it.
- **Find ideas** with the search box (titles, notes, tags and captions), the filters (Pinned, With pictures, Made into videos, Not used yet), a project, and the sort (recently changed, newest, oldest, title).

Pictures are shrunk to at most 1600 px (never enlarged) and kept in `user-data/media/images/ideas/`. HEIC from an iPhone works too. Deleting an idea deletes its pictures; videos made from it stay.

---
