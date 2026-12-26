# Auto-pilot: page scripts

Loaded in the order `../addon.json` lists them (one shared global scope, so a name used by the studio can't be reused here).

- `ai-scripts.js`: the AI Scripts page and a project's Prompts tab (User instructions until 2026-12-19)
- `chat.js`: the shared state, small helpers and the chat on screen
- `page.js`: the Auto-pilot page's frame and header
- `chat-list.js`: the chat list, and how a chat's messages are drawn
- `saved-prompts.js`: saved prompts (/name), sending and answering
- `side-panel.js`: the side panel and the Settings pop-up
- `page-jobs.js`: what the model asked an open page to do: builds, 3D things and worlds, covers, studio packs (`JOBS`: one entry for each kind)
- `connections.js`: Connections → AI agents
- `workflows-page.js`: (2026-12-19) the Workflows section: its shared state and addresses, the cards page, New, Copy, Delete, the Run pop-up, Site Settings → Workflows and ⌘⇧U
- `workflow-editor.js`: one workflow's editor: its header, the Diagram and Chats tabs, saving
- `workflow-diagram.js` (Copy, Duplicate and Paste buttons above the diagram, 2026-12-24): the diagram: nodes, links, the ＋ after a node (adds a step or a condition right after it, or pastes from the clipboard), dragging, picking, copy and paste, Tidy
- `workflow-panel.js`: the settings under the diagram, with a side menu of symbols (2026-12-26): a step's (Setup, Prompts, Data, Tools), a condition's (Check, Ways), Start's or a link's settings; the alerts and a summary (Alerts, About)
- `workflow-chats.js`: the Chats tab: runs, the combined chat and each step's chat, OK and Stop
- `workflows.css`: their look
- `pinned-chat.js`: the pinned chat; loads last: it starts the timers and puts the page into the studio

- `mcp-page.js`: the MCP server tab (`/autopilot/mcp`): what MCP is, whether it is on, and a button to its settings (the panel itself is the MCP server add-on's).
