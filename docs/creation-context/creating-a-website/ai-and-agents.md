# AI and agents

"since we want agent to have most control" and "nothing should need a person to do anything other than chat with the model" (2026-12). At the same time the owner keeps every decision that matters. Both are possible when the app has clear tools, clear permissions and clear guides.

## Same powers for people and agents
- Whatever a person can do on a page, an agent has a tool or route for. Whatever an agent can make, a person can make by hand with sliders and a preview.
- Ask the reverse question each round: "is this available to Auto-pilot?" and "can a user do this without an agent?"
- When an agent worked round something with its own script, **build that into the app**.

## Guides for outside agents
- A folder, not one file. `main.md` first: the owner's instructions, the safety rules, then which file each task needs. "if the agent only needs to perform a specific task, it still will have to read the entire file".
- A full recipe for each whole job, the format of every document, what the app does by itself, and a list of lessons.
- Buttons that copy a ready message for an agent, with paths worked out, never written in.
- Prompts list what exists already, so nothing is made twice.
- An agent may correct the guides when something was wrong. After any mistake, the guide changes too.

## The owner's own rules (Prompts)
| Kind | Meaning |
|---|---|
| **Global instructions** | Always apply. Cards by topic, each on or off |
| **Creation styles** | Tastes; a project picks one per heading (look, characters, pace…) |
| **Guides** | How-to knowledge, each with a "read it when…" line, opened only when needed |
| **Project instructions** | For one project; they win over the general ones |

- The owner's rules win over the app's advice, never over safety.
- Skills found on the web are saved here as cards, with their source, so every agent and model can use them.
- No length limits. Sample cards for a new user.

## Auto-pilot: an agent inside the app
**Shape:** a chat page; a small chat box that can stay open on every page (one box that folds into a bar); its settings in Site Settings.

- **Any model the user has:** free, local or paid, added in Connections → AI agents with Test. A list fetched from a provider is there to tick, or "Add all".
- **Jobs, not one model:** which model writes, looks at pictures, draws, checks, in order. At a limit the next one takes over, and the chat says so.
- **Paid models** only with caps on tokens and money, and a Never switch. Keys never come back out.
- **Permissions** per group and per tool: Allowed, Ask me, Never. The app, not the model, decides how risky a tool is. Building, publishing and deleting ask at first.
- **Undo a whole message.** What it made goes to Recently deleted.
- **Small prompts:** search instead of sending lists; load a tool's description when needed; keep the start of the prompt the same so providers can reuse it; pass ids, not contents.
- **The app does the mechanical steps.** The model writes and chooses; code checks, fills in, builds and measures.
- **Every tool answer** says what changed, what is still wrong and what to call next. An error carries the corrected call.
- **It looks at what it made:** pictures from the drawn file, frames of the finished video, and the app's own measurements. Reading the description isn't looking.
- **Stops and asks** when unsure of the owner's meaning, and says when it gave up on a drawing instead of using a bad one.

## Workflows: many small agents
"each step can only do things it is supposed to" (2026-12-18). One long chat forgets and drifts, so a job can be a chain:
- Each step has its own instructions, tools, models, guides and a **checked output** that the next step takes as final.
- Conditions, steps side by side, sending back with a limit, the owner's OK before a risky one.
- A diagram to draw it, a page of cards for all of them, an address for each run, and all its chats together.
- Ready-made ones that can't be edited, only copied. Import, export and share them in packs.

## MCP server
Lets Claude and other assistants on the computer use the same tools with the same permissions. Off until turned on, this computer only, and a page that explains in plain words what it is.

## Local models
Ship none. Each has its own folder and small program on a local port, and answers for a **role**. Start on demand, stop when idle. Say what each needs in memory and disk before it is set up; the owner decides on every download.

## Judging what AI makes
- "valid" is not "good". Check it by looking, against what was asked.
- Give warnings the model must fix, for things code can see: nobody moves, a head is cut off, nobody speaks, music is missing.
- When a run is bad, read the whole run: which step had too little information, too many tools or a guide it didn't read. Fix the app and the guide, not that one result.
- Report **what the app did, what the agent did, what a person did.** The aim is that a person only asks.
- Suggest free ways first when asked to raise quality. The owner turned down anything that automates another company's chat website.

## Respect in content
Speak of gods, historical figures and real people with proper respect. Draw a known figure properly once and reuse it; never let an object or a stranger stand in. Real people's private lives, and anything misleading, stay out.
