# Agent autopilot

The instructions an AI agent (Claude Code or another) needs to operate Pixel Studios: **`agents/`**, starting at
[agents/main.md](agents/main.md). The studio serves them as one guide (`GET /api/docs/agents`) and offers their sample
instructions and styles. Its **`server/`** is the script inbox agents hand scripts into (`/api/agent-scripts`) and that
guide's route. The inbox folder isn't watched: AI Scripts has a **⟳ Refresh** button.

**Without this folder** (take it out of `user-additional-features/` and restart), Concepts → AI Scripts and User's
instructions, a project's User instructions, the page "Instructions for AI agents" and the buttons that copy a message
for an agent say **"Agent autopilot cannot connect"**, explain what an agent can do with it, and say to ask the administrator Your scripts, instructions, styles and guides stay in
`user-data/` untouched. Its **`page/`** is the AI Scripts screen (the list, a script's pop-up, **Ask an AI agent**). The User's
instructions screens stay in the app; without the folder the studio takes no scripts from agents.
