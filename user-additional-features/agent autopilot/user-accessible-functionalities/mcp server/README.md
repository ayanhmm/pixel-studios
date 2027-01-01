# Auto-pilot: MCP server

Lets AI assistants on this computer (Claude Code, Claude Desktop, any MCP client) use the studio through Auto-pilot's own tools, over the Model Context Protocol (MCP). It is a thin adapter: the tools are Auto-pilot's (`tools.AutopilotTools`), offered as they are; nothing here makes a tool of its own except `save_draft` (below).

**Off until the owner turns it on** in Site Settings → Auto-pilot → MCP server. When on it listens at `http://127.0.0.1:8766/mcp` (port changeable), on this computer only: it never binds to the network, and it refuses any request whose Host or Origin isn't this computer.

## What it offers

- The **read** groups (Reading the studio, Reading the guides, Looking at pictures, Looking at 3D objects) and the **edit** groups (Writing video documents, Creating videos and projects, Scenes and video settings, Pictures and cards, Templates and blocks, Movements, Sounds and music, Watermarks, Ideas, Reviews, 3D characters, 3D props, worlds and movements, Blocky 3D art). **Building videos** (2027-01-01) is its own group, off until the owner ticks it, and then only its tools that Permissions set to Allowed (the group starts at Ask me). Deletes, drawing and the rest come later; the panel names them under "Not over MCP yet".
- **The guides** (checked 2026-12-27): `list_guides` lists the agents' files and every one of the owner's guides, `read_guide` reads one by name or id, `step_guide` gives a stage's rules. Writing a guide (`save_guide`, group *Changing instructions*) isn't offered over MCP.
- Only tools whose Settings → Permissions setting is **Allowed**. A tool set to Ask me or Never isn't offered (an MCP client can't show Auto-pilot's ask card), and pausing Auto-pilot pauses MCP calls too.
- The owner can untick groups in the panel to offer fewer. Groups added later (the 3D and looking ones, 2026-12-26) are ticked only where no choice was saved yet.
- **Work a studio page does** (3D things, covers): `McpToolbox` hands it to `AutopilotPageJobs.askOutside`, where an open Auto-pilot tab or the hidden page finds it beside the chats' jobs. The call waits up to 45 seconds; after that `wait_for_page_jobs` gives the result. A session that ends still gets what it asked for made.
- **Builds** (`build_video`, pageJob kind `build`) don't wait: the call answers at once with the job id and says to use `wait_for_page_jobs` or `build_status`. When no page can take it now (the hidden page switched off, Google Chrome missing, or the hidden page's own problem), the answer says so. The MUST FIX and music checks of `build_video` stay. `render_scene`, `cancel_build`, `picture_queues`, `check_built_video` and `build_status` come with the group.
- **Pictures** a tool looks at go to the assistant as pictures (`McpSessionContext.look`), not to one of Auto-pilot's models.

## How MCP sessions map to Auto-pilot

Each MCP session is like one Auto-pilot chat's working space, kept in memory only: its drafts (`save_draft`, `write_video_document`'s stand-in), the snapshots `update_video` keeps for undo, and the list of what it made. It isn't an Auto-pilot chat: it isn't in the chat list, isn't saved, and ends when the client ends it, after an hour idle, when the server is turned off, or when the studio restarts. MCP calls never call Auto-pilot's own models (the assistant on the other end is the model), so they cost nothing and don't count toward Caps.

Held back over MCP for now, with the reason the client is given: `load_tools` (every tool is listed already), `finish_step` and `next_line` (a workflow's step only), `review_video` and `ask_guides` (need Auto-pilot's model), `write_video_document` (needs Auto-pilot's model: use `save_draft`), `undo_turn` (chats only).

## Adding it to Claude

- Claude Code: `claude mcp add --transport http pixel-studios http://127.0.0.1:8766/mcp`
- Claude Desktop (stdio only): add to its config `{"mcpServers": {"pixel-studios": {"command": "<this folder>/stdio-bridge.sh", "args": ["--port", "8766"]}}}`. The panel shows both with the real path and port, with Copy buttons.

## Its data

`user-data/` in this folder (made when first needed): `settings.json` (on, port, groups) and `calls.json` (the last 200 MCP calls: when, which tool, how long, ok or not; never the arguments). Delete the folder and it starts over, off.

- `addon.json`: what the studio shows for it.
- `server/`: the MCP server, its settings routes and the stdio bridge.
- `page/`: its settings panel (Site Settings → Auto-pilot → MCP server).
- `stdio-bridge.bat`: the same for Windows. There the panel gives `{"command": "cmd", "args": ["/c", "<this folder>\\stdio-bridge.bat", …]}`.
- `stdio-bridge.sh`: starts the stdio bridge for clients that only speak stdio.
