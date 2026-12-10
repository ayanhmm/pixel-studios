# Auto-pilot: page scripts

Loaded in the order `../addon.json` lists them (one shared global scope, so a name used by the studio can't be reused here).

- `ai-scripts.js`: the AI Scripts page and a project's User instructions
- `chat.js`: the shared state, small helpers and the chat on screen
- `page.js`: the Auto-pilot page's frame and header
- `chat-list.js`: the chat list, and how a chat's messages are drawn
- `saved-prompts.js`: saved prompts (/name), sending and answering
- `side-panel.js`: the side panel and the Settings pop-up
- `page-jobs.js`: builds and 3D saves the model asked for, done by an open page
- `connections.js`: Connections → AI agents
- `pinned-chat.js`: the pinned chat; loads last: it starts the timers and puts the page into the studio
