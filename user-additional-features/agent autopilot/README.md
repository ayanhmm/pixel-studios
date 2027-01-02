# Agent autopilot

The instructions an AI agent (Claude Code or another) needs to operate Pixel Studios: **`agents/`**, starting at
[agents/main.md](agents/main.md). The studio serves them as one guide (`GET /api/docs/agents`) and offers their sample
instructions and styles. Its **`server/`** is the script inbox agents hand scripts into (`/api/agent-scripts`) and that
guide's route. The inbox folder isn't watched: AI Scripts has a **⟳ Refresh** button.

**Without this folder** (take it out of `user-additional-features/` and restart), Concepts → AI Scripts and User's
instructions, a project's Prompts tab (once User instructions), the page "Instructions for AI agents" and the buttons that copy a message
for an agent say **"Agent autopilot cannot connect"**, explain what an agent can do with it, and say to ask the administrator Your scripts, instructions, styles and guides stay in
`user-data/` untouched. Its **`page/`** is the AI Scripts screen (the list, a script's pop-up, **Ask an AI agent**). The User's
instructions screens stay in the app; without the folder the studio takes no scripts from agents.

## Auto-pilot (2026-12-08)

A page where the owner chats with an AI model they connect, and the model makes things in the studio with the tools the
owner allows (user guide: docs/guide/06-ai-scripts-and-auto-pilot.md → Auto-pilot). Parts:
- `server/web/AutopilotRoutes.java`: the routes under `/api/autopilot` (state, providers and keys, settings, usage, page jobs, chats); `server/service/` does the work, `server/validation/` checks requests (`server/README.md` shows how the folders fit).
- `server/chat/`: chats (`AutopilotChat`: their files, the one worker thread and its queue) and what happens in one.
- `server/tools/`: what every group's tools share (`AutopilotTools`: calling the studio's own API with `RequestExecutor.call`, cutting long answers into parts) and which tools a chat is offered, found in the installed folders below (`Part`). `server/api/ToolGroup.java`: the permission groups (id and default). (2027-01-02) Everything Auto-pilot is told, the tools' descriptions, settings and progress lines, the groups' names and the chat's instructions, is in `resources/configs/autopilot/words.json` and in each folder's own `resources/configs/autopilot/words.json` (`server/dao/AutopilotWords`); the tools and every permission stay in the code.
- `user-accessible-functionalities/` (2026-12-09, owner; built like `open apis/user-accessible-apis/`, named in `addon.json` → `holds`): **one folder per group of tools**, each with its `addon.json`, `server/<Class>.java` and its tools' words in `resources/configs/autopilot/words.json` (an add-on server that is also an `AutopilotTools.Part`: its tools, their one-line summaries, running them):
  - `reading the studio/` (`AutopilotReadingTools`): studio_overview, open_video, open_project, search_catalog (by meaning when the studio can, close matches marked; else any word, best first; gives movable parts, 3D, variants; an empty search says so and where projects are), search_studio (2026-12-16: the studio's one search, `GET /api/search`, across every source, by meaning for the sources the owner put in the semantic index, else by words; one line per result; `sources_list: true` lists the sources), pick_best_match (2026-12-21: 2 to 4 descriptions of one card, sound or video searched at once and put together, those found by more descriptions and closer first, to look at and pick from), studio_resources (lists the semantic index reads are cut short, with a pointer to searching), build_status, wait_for_page_jobs (waits up to 5 min for this chat's builds and 3D saves; gives a saved 3D character's picture id)
  - `reading the guides/` (`AutopilotGuideTools`): list_guides, read_guide, step_guide (2026-12-17: one stage of building a video step by step, with what the video has so far), ask_guides
  - `looking at pictures/` (`AutopilotPictureTools`): look_at_picture (an SVG drawing, or one of its variants, is first drawn as a PNG by headless Chrome, else rsvg-convert, so Auto-pilot can check its own drawings)
  - `watching compiled videos/` (`AutopilotVideoReview`): review_video (2026-12-14): after a Compile, the studio's checks of the finished video, the page's warnings sent with the build, and three pictures of each scene judged against its words by the Looking at pictures model; capped per owner message by Settings → Reviews after a Compile (`review_rounds`, 0–3, 0 = only when asked)
  - `writing video documents/` (`AutopilotDraftTools`): write_video_document, check_video_document, show_draft
  - `creating videos and projects/` (`AutopilotCreateTools`): create_video, start_video (2026-12-17: an empty video to build step by step), update_video, create_project, undo_turn (2026-12-17: undo what it did for this or the previous owner message)
  - `building videos/` (`AutopilotBuildTools`): build_video (a page job), save_video_copy, render_scene, picture_queues (2026-12-29: the card pictures waiting in each connection's line), voices_plan, make_all_voices and voices_progress (2027-01-01: a video's missing voices, each in its connection's line at its limits; an agent asks for them all at once, never one by one), cancel_build, check_built_video (2026-12-17: ffmpeg's facts about the compiled video: length, loudness, scenes, blank-looking scenes, credits; `AutopilotBuiltVideoCheck`)
  - `deleting/` (`AutopilotDeleteTools`): delete_video, and scenes, cards, pictures, variants, audio, templates, blocks, movements, aspects, watermarks, ideas, film projects, saved edits (all to Recently deleted)
  - (later 2026-12-09, owner: "all functionalities that the website provides") `scenes and video settings/`, `pictures and cards/`, `drawing pictures/`, `templates and blocks/`, `movements and movable parts/`, `voices/`, `sounds and music/`, `film editor/`, `watermarks/`, `ideas/`, `models on this mac/`, `changing instructions/`, `publishing/` (made by a generator: each tool is one studio route, `AutopilotTools.RoutePart` / `RouteTool`: `{id}` parts of the path are checked as ids, `?a,b` are query values, `?@k` sends the Catalog picture `k` as the uploaded file, the rest is the body; `made` records it in This chat), and `3d characters/` (`AutopilotCharacter3dTools`: character_parts, try_3d_character, save_3d_character as a page job; character_parts starts with how a spec looks, and a spec with keys, ids or colours the builder doesn't know is refused, saying which).
  - Ready-made pieces (2026-12-09, owner: "allow the models to access the user-readymade items from the drawing desk"): `drawing_shapes` reads the packs' index (all packs' names, or one pack's layers and colours), `get_shapes` a few shapes' SVG, `compose_from_shapes` puts a character (on the rig, jointed if asked, recoloured), place or thing together from them and saves it (or redoes `image_id`); these are the drawing desk's own routes (its README).
  - Drawing (2026-12-09, found testing with FreeLLMAPI models): `read_drawing` gives a drawing's SVG to start from; draw_picture of a character or animal is refused until the owner's drawing guide for it (Characters & rigs / Animals & things, `when` mentions drawing) is read in that chat; a name already in the Catalog is refused (fix it with change_drawing, so one name is one picture); after drawing or changing, the answer lists the movable parts found, what a jointed character usually also has, the house joints to check, and says to look at it and fix only what's wrong.

  - `debugging/` (2026-12-21, `AutopilotDebugTools`): investigate_chat, investigate_run (a chat's or run's digest: failures, tools that kept failing, quiet gaps, what it waits on, a verdict; read-only), list_chats.
  - `raising issues/` (2026-12-21, `AutopilotIssueTools`): raise_issue (asks the owner first unless they allowed it for that chat or set it to Allowed; kept in `user-data/autopilot/issues/`, sent to the form in `resources/configs/issues.json` only when that file turns sending on), list_issues.
  - `workflows/` (2026-12-19, `AutopilotWorkflowTools`): list_workflows, read_workflow, create_workflow (or a copy), update_workflow, run_workflow (always asks the owner first), list_workflow_runs, workflow_run_status, stop_workflow_run. The owner's OK on a step that waits has no tool.

  - `mcp server/` (2026-12-24, owner: an MCP server inside Auto-pilot): no tools of its own; it offers the read and edit groups' tools above over MCP, and Building videos once ticked (2027-01-01) to AI assistants on this computer (Claude Code, Claude Desktop), off until Site Settings → Auto-pilot → MCP server. Its own README says how sessions map to chats and what it holds back.

  A folder taken away takes its tools with it: Auto-pilot isn't offered them, and Settings → Permissions lists that group under **Not available** with "Contact the app administrator to get it." So does the settings group (settings, sign-ins, accounts, backups), which has no folder on purpose.
- Tools load on demand (2026-12-09, found testing: one question cost 467,000 tokens with all 116 tools sent each step): a chat is offered the core groups (`AutopilotToolOffering.CORE`: reading, guides, pictures, drafting, creating) and `load_tools {groups}`, always allowed; the system prompt's "More tools" section lists the other allowed or Ask me groups; loaded groups stay for that chat (`tool_groups`). Older tool answers (beyond the last three) are cut to 1,200 characters and long arguments of older calls (a whole SVG) to 200 before each step (`AutopilotTurn.slim`).
- `server/chat/AutopilotPageRunner.java` (later 2026-12-09, owner: "nothing should need a person to do anything other than chat with the model"): page jobs (builds, saving a 3D character) are done by an open Auto-pilot tab (it asks `GET /api/autopilot/jobs?runner=1` every 5 s). When a job waits and no tab has asked for 20 s, the studio starts Google Chrome headless (`--headless=new`, SwiftShader WebGL, profile in `user-data/autopilot/hidden-page/`) on its own `/autopilot` page, and stops it two minutes after the last job, or with the studio. Setting `hidden_page` (default on; the tests turn it off); `/api/autopilot` → `hidden_page {on, open, problem, chrome}`.
- `server/llm/AutopilotRouter.java`: which model answers a job, switching on limits, cooldowns, limits learned from response headers. (2026-12-09, found testing on FreeLLMAPI) A model rests exactly as long as the provider says when it says; the 2 min → 10 min → 1 h → day steps only when it doesn't. When no model answered but one will be free within eleven minutes (FreeLLMAPI's shared limit says 120–600 s; when two models of one provider give the same wait, its other models rest too instead of being asked), the call waits and tries again (up to three rounds) instead of failing. A provider may list up to 1,000 models.
- `server/llm/AutopilotLlm.java`: the three API styles (OpenAI-style, Anthropic Messages, Gemini generateContent) in one form.
- `server/dao/AutopilotData.java`: its files in `user-data/autopilot/` (`providers.json`, `settings.json`, `usage.json`, `limits.json`, `chats/`).
- `page/*.js` (listed in `addon.json`, see `page/README.md`) and `page/autopilot.css`: the Auto-pilot page, Connections → AI agents, and the build runner (an open page runs `window.pixelStudios.makeAllScenes`). It also puts them in the studio itself: the left-menu entry and page through `addOnPage`, the AI agents group in Connections through `addOnConnGroup` (the studio's general hooks), so without this add-on neither exists. `page/icons/autopilot.svg` is its icon.
- `resources/configs/providers.json`: the providers offered (`{name, style, url, plan, keysAt}`; its README).
- `start.sh`: Auto-pilot on its own, like the other add-ons (`addon-start.sh`: a private studio on this folder's `user-data/`, port 8771, page `/addon/agent-autopilot?alone=1`, where the add-on's page is Auto-pilot instead of AI Scripts).

Later 2026-12-09: shared settings (Jobs, Permissions, Rules & prompts, Caps) moved from the side panel into a ⚙ Settings pop-up in the page header; a chat's Rename, 📌 Pin, Export and Delete are in This chat (owner: no ⋮ menu by the title), and Delete or right-click on a chat in the list deletes it; Fetch the list shows the models found to tick or Add all; each model column has a ?. Earlier 2026-12-09: approval cards show the tool's real values to change before allowing, and take a reason with Deny; the paid-model card says what an answer may cost; **Rules & prompts** (rules for every chat in `user-data/autopilot/rules.md`, saved prompts as `/name`); a money cap leaves paid models out instead of stopping; an empty or unreadable answer (or no JSON from the writing model) moves on to the next model. Also: chats renamed in place (double-click, F2 or ✎), pinned (can't be deleted while pinned), searched by name and content, grouped by day; a draft kept per chat; copy a message; ↓ Newest; Export as Markdown.

What the models are told (2026-12-09, owner): the owner's User's instructions and rules.md in every chat; a project's own instructions and style picks (`AutopilotResources.projectInstructions`, the agents' `project-instructions/<id>.md` text) in `open_project` and in the writing model's prompt when it writes for that project (or for one of its videos); the owner's guides as an index only (`AutopilotResources.guideIndex`: id, group, title, when): the chat model reads one with `read_guide`, and the writing model may first answer `{"need_guides": [ids]}` (at most 5) and is then given them once. The draft's step says which guides were read. Later the same day (owner: "make sure the agent has all the resources and proper instructions to write a complete script"): the writing model also gets `AutopilotResources.studioResources` (templates, blocks by slot, the project's voice cards and cards, dialogue deliveries, movements, aspects, Catalog pictures with 3D/rigged/variants, audio, background videos, watermarks, generators, local models) and a "Use the whole studio" instruction, and may ask for the format guides `AutopilotResources.FORMAT_GUIDES` by name as well as `gd-` ids; the chat model has the same list as the tool studio_resources.

Keys are pasted by the owner into the page and never leave the server again. A provider on this Mac needs none, but may take one (optional box): FreeLLMAPI needs its unified API key.

## Create gate, icons and casts (2026-12-09)
- Emoji-like Catalog pictures (tag `bold`) are flagged `[icon]` and never used; a draft with one is rewritten once automatically.
- `create_video` / `update_video` run a dry import first and refuse ("Not made yet") drafts with icons, characters that don't act (no talks/moves/pose), or casts the import would leave out. `as_is: true` overrides, but always asks the owner.
- `cleanCasts` removes unknown cast keys, non-step moves (`talk` becomes `talks`) and bad `hide`; `fixVoiceModels` replaces an invented voice model id.
- Router: short waits up to 11 min are waited out; a shared limit is assumed only for equal short waits; models refusing tools rest 6 h. Gemini calls made by other models get a placeholder thoughtSignature.
- Google AI Studio (Gemini) is a provider like the others; added models are guessed (vision on, speech/image/music disabled).

## Covers and Catalog details (2026-12-09, owner)
- **Covers:** where the cover maker add-on is installed, the writer is told to write `cover` (the video's own shape) and one or two named `covers` (YouTube thumbnail 1280×720, Instagram post 1080×1080) with the main characters by picture name, side by side. A draft without them says so, and `create_video` refuses a new video without a cover and covers (`as_is` asks the owner); `update_video` doesn't force one.
- **Catalog items it makes** (`draw_picture`, `compose_from_shapes`, `save_3d_character`; not a redo with `image_id`): refused until it has a `description` (20–2,000 characters) and 2–12 tags (character, place or thing first; where it came from is never a tag; a 3D one also `3d`), optional `aliases`. After saving, the description, `source: "Auto-pilot"` and aliases are set (a 3D character's on its page job) and the answer lists the stored tags. `change_picture` takes description, tags, aliases too.

## Reviews and the pinned chat (2026-12-09, owner)
- **Pinned chat:** a small chat panel at the bottom right of every studio page except Auto-pilot's own (🤖 Auto-pilot button → panel). ▾ folds it to its title bar, ⤢ opens the full page, ✕ closes it to the button; open or folded is kept. It shows the same chat (pick or start one), approvals included, and can add "(the owner is looking at video …, scene n)" to each message so "fix this" knows where.
- **Reviews** (the studio's own, `Reviews.java`; routes in agents/api.md): notes pinned to a time on a video or a scene. A scene's panel has a Reviews tab (its own notes); the Final video panel (and the post-production video's) has a Reviews tab with all of them. Cards: red = to do, yellow = picked by agent, green = resolved; each has a thread of comments with the same two marks, 📍 uses the player's time, the time chip jumps the player.
- **Agent:** the `reviews` group (`list_reviews`, `pick_review` with a note, `comment_on_review`): "fix the open reviews" lists the open ones, fixes each, and marks it picked with a note of what changed. It never resolves; only the owner does, so the agent doesn't pick it on the next pass. An owner's new comment in the thread opens it again.

## Reviews on versions, the chat box, smarter routing (2026-12-09)
- **Reviews** can be named (≤ 60, shown as the title of a collapsible card), say which version they are about (the Final video, or a saved post-production video: `version`), and are edited on the card itself (no pop-up).
- **Pinned chat**: collapsing (▾) turns the whole box into one bar at the bottom right; click it to open again. Header buttons are symbol-only with names on hover.
- **Learned capabilities**: a refusal that says the model has no tools or can't take pictures is remembered for a week (`limits.json` → `cant`), and the router skips it for those requests at once.
- **Order by recent success** (Settings → Jobs, off by default): each job's models are asked best first by their last 20 answers (`scores.json`); ties keep your order.
- **Several keys per provider**: paste another key in the provider's details to add it; they're counted, never shown; a key that hits its limit or is refused rests (`keyrest.json`) and the next is used at once. Each has a 🗑 by number.
- **Music beds and sound effects** (2026-12-09): the Sounds and music group has `music_moods`, `render_music_bed`, `save_music_bed`, `sfx_starters`, `render_sound_effect`, `save_sound_effect`, `check_abc_tune` and the sfxr tools (`sfxr_presets`, `make_sfxr_sound`, `render_sfxr_sound`, `save_sfxr_sound`) (voice studio add-on routes); a saved bed is a video's music through `background_music {track}`. See agents/media.md.
- **Equaliser** (2026-12-18): `equalisers`, `try_equaliser`, `equalise_audio`, `save_equaliser` (voice studio add-on routes), and `equaliser` in `set_video_settings`. See agents/media.md.
- **3D props and movements** (2026-12-09): `agents/media.md` lists the eight built-in clip movements (`m3d-clip-…`) and the owner's page-side makers (**🎞 Make a movement**, **🧱 Make a prop**: not API calls; a new prop is a new recipe file in the prop maker's `recipes/`). Sculta's guide text now lives in the Sculta prop maker's README.
- **3D worlds, covers, studio packs** (2026-12-26): folders `3d worlds/` (in the group "3D props, worlds and movements"), `covers/` (in "Pictures and cards") and `studio packs/` (a group of its own, Ask me at first; listing is reading). Every page job's kind and words are in `server/tools/PageJobKind.java`, done by `page/page-jobs.js` (`JOBS`).
- **3D scenes** (2026-12-26): folder `3d scenes/`, in the group "3D props, worlds and movements"; the page job `scene3d` is done by the 3D scene maker's own `make`.
- **3D** (2026-12-10): groups `3d props and movements/` (make props from recipes or shapes, keep recipes, make or import movements; page jobs) and `looking at 3d objects/` (`look_at_3d_object`, read-only, the picture shows in the chat). Agents look at a 3D object from several sides before using it.
- **Accuracy scores** (2026-12-10): shown in Catalog search; `accuracy_scores`, `list_scorers` (reading), `score_catalog_item` (Models on this Mac: asks first).
- **Usage notes** (2026-12-27): `connection_notes` (reading; also over MCP) gives the owner's notes on every connection, by kind or id. The voices of each voice model, with their notes, are in the studio lists the video writer gets, so a voice is picked by how it sounds. A provider's notes: its pop-up's Usage notes tab, `POST /api/autopilot/providers/<id>/notes`; built-in ones are `usageNotes` in `resources/configs/providers.json`.

## Stop, warnings, tag search and variants (2026-12-12)
- **Stop and Pause:** Stop is seen at once (the chat says *Stopping…*, both Stop buttons turn off) and cuts a model call or a wait for a resting model short (`server/api/StopSignal.java`, checked by `AutopilotLlm`, `AutopilotRouter`); a tool already running finishes. The chat no longer redraws its buttons every second, and the studio's page-wide refresh (every 2 s while anything changes) keeps the chat panel as it is, so a click on Stop isn't lost. Pause now ends a chat as *stopped* ("Paused: …"), so **Continue** picks it up once Pause is off.
- **Tag search:** `search_catalog` takes `tags` (whole tags, all must match), `match` (`any` or `all`) and plurals; `catalog_tags` lists every tag with its count. A new `draw_picture` or `compose_from_shapes` whose name matches a Catalog picture of the same kind is refused with those pictures listed until it passes `new_anyway: true`. The writer's Catalog list puts the project's own pictures first, then those closest to the brief.
- **Warnings:** `build_video` doesn't start while the video has a MUST FIX warning (a scene left out, a missing picture: the studio's own warnings, as `video_warnings` lists them), unless `anyway: true`. A note such as a voice or a scene file that Compile makes again never holds it.
- **Variants follow a change:** after `change_drawing` (or `compose_from_shapes` with `image_id`), the answer lists the picture's other variants and how to change each (`AutopilotVariantFollowUp`); ending without them brings one reminder.
- **Linux:** `look_at_picture` also finds `rsvg-convert` in `/usr/bin`.
- Tests: `test/java/AutopilotFixes.java` (in the autopilot group).

## New chat, a check before done, and lighter requests (2026-12-12)
- **New chat:** ＋ by *Chats* on the page had no action; it now opens an empty chat (its address is `/autopilot`, the box is ready to type in, the old chat's unsent words stay with it). The pinned chat has a ＋ too, and picking a chat or *＋ New chat* in its list now redraws it (it didn't). The page's 2-second redraw puts the cursor back in the box being typed in.
- **Check before done** (`server/tools/AutopilotFinalCheck.java`): for each message of the owner's, the chat keeps the pictures it drew or changed and the videos it changed. When the model ends its turn, a drawing it never looked at (`look_at_picture`) or a video that still has warnings brings one reminder for that message, which also asks it to read the owner's message again. A scene tool (`add_scene`, `change_scene`, `set_video_card`…) now answers with the video's warnings when it has any, as `create_video` and `update_video` already did.
- **Instructions:** check every picture and video before saying it's done, never say done without a tool showing it, put steps that don't depend on each other in one answer, call `studio_overview` once per chat, don't repeat a search.
- **Lighter requests:** older long tool answers are shortened in batches (once they add up to 24,000 characters or four wait), not one per step, so the start of each request stays the same and a provider's prompt cache (Anthropic, OpenAI, Gemini) keeps matching; a shortened answer keeps the ids it named. The standing instructions are put together once a step (they were twice).
- **Lighter saving:** a status line ("Thinking…", a tool's name) isn't written to the chat's file (the page reads it from memory); chat files are written as one line, not pretty-printed; the chat list reads a chat's file again only when it changed (it parsed every chat every 15 seconds, holding the lock the working chat needs).
- Tests: `finalCheck` in `test/java/AutopilotFixes.java`.

## Model memory (2026-12-16, owner)
Goal: a model that can remember a chat isn't sent the whole prompt again at every step, and a change of model is safe. The app's own history stays the source of truth; a provider's copy is only a shortcut.
- **Steady start.** Every request goes fixed → changing: the rules, the owner's instructions and rules, the guide index, then the date, the list of tool groups that can be loaded and the summary (the only things that change, last in the instructions), the tool definitions, the history. `load_tools` only *adds* tools to the end of the list (core tools, `load_tools`, then each loaded group in the order loaded), and the "More tools" list no longer marks what is loaded, so the instructions and the tools before it stay byte for byte as they were. The writing model's request is the format (`video-json.md`, then `rules.md`), the owner's instructions and the guide index as standing text; the project's own instructions, the studio's resources and then the brief are in its message.
- **Provider field `memory`** (Connections → AI agents → provider → Details): `none` (default: send everything; FreeLLMAPI), `prefix` (the provider caches the steady start by itself; the chat notes "N of M input tokens came from <model>'s cache"), `explicit` (Gemini only: the chat's instructions and tools are saved once with Google as a cached content, `AutopilotRemembered`/`AutopilotGeminiCache`; the record {handle, expires, fingerprint} is kept in the chat's `memory`; later calls send only the handle and the history). Explicit caching is free of charge on `gemini-3-flash-preview` and `gemini-3.6-flash` and "Not available" on the free tier for some other models (3.1 Pro Preview, the Flash-Lite models; Google's pricing page, read 2026-12-15): there Google refuses the copy, Auto-pilot asks once an hour and sends everything. `server` (Gemini Interactions with `previous_interaction_id`) is **not built**.
- **Per-model override.** Each model row on the provider's card has a Memory column (as provider, none, prefix, explicit; explicit only for gemini style, with the free-tier rule in its ? text). The effective mode is the model's own, else its provider's, else none (`AutopilotMemory.mode(provider, model)`), read by the router and `AutopilotRemembered`.
- **Per model.** One record per chat, per model and per job (`<provider/model>|talking`): a copy is made for one model and works only with it. Before each call the router looks for a live record of the model it chose; one that is missing, about to expire (30 s), out of date (instructions, tools or key changed) or dead on Google's side (403/404 "CachedContent not found") only means the full request is sent, without a word to the owner (a dead one is dropped).
- **Sticky model.** After a fallback the chat stays on the model that answered for `sticky_cooldown_seconds` (default 5 minutes, `resources/configs/memory.json`), then tries the first model again; one answer from the first model ends the hold. Before, every step asked the first model again, and every flip was a cold start.
- **Switching.** The model that takes over (when it has no live record) gets the instructions, the tools, and the summary plus the last `switch_keep_messages` messages with the older steps as a short digest. The chat's note says "Switched from X to Y: why; full prompt resent (about N tokens)" (or "its saved copy of this chat is still live, only the new part is sent").
- On Google's free tier prompts may be used to improve Google's products (said in the provider's pop-up and its ? text).
Tests: `AutopilotMemoryTests` (steady start, writing start, saved copy made/reused/expired/dead/refused, per model, sticky, shortened history, note) and `AutopilotMemoryUnitTest`.

## Searching instead of whole lists (2026-12-16)

The owner: "when we later have to share the above with the agent auto pilot, we can simply ask him to search the index
rather than sending the entire index in the prompts", and the same for the AI agents.

- **search_studio** (reading): the studio's one search (`GET /api/search`, core `pixelstudios.search`), never the semantic
  search add-on itself, so it answers by words without it. Shared code: `server/tools/AutopilotStudioSearch`.
- **The writing model's need_search**: in its first reply, beside `need_guides`, it may ask `{"need_search": [{"source",
  "q"}]}` (at most 8 since 2026-12-21, 10 matches each); it is given the matches, then writes. The sources are named in its prompt.
  (2026-12-21) `{"source", "for": a card's name, "qs": [2 to 4 descriptions]}` searches one card several ways and gives the
  candidates put together (`AutopilotStudioSearch.best`, as pick_best_match does); its prompt asks for this for every
  character, place, thing, background video and sound, described in plain words rather than by tags alone.
- **studio_resources** (and the writer's lists): a Catalog list the semantic index reads is cut to 60 (videos 30) with a
  line saying to search for the rest; lists it doesn't read stay as they were (300, videos 80).
- **The AI agents** (`agents/main.md`, `agents/api.md`): search `GET /api/search` rather than reading whole lists or
  index files.
- Tests: `AutopilotMaking.studioSearch` (the tool, the sources list, a bad source, need_search, pick_best_match and need_search's qs).

## When another add-on is missing (2026-12-16)

The owner: "if some addons are absent for a user, the auto pilot will be able to handle those scenarios for all addons
right?" Auto-pilot never imports another add-on; it asks core whether one is on (`AddOns.has`).

- **A whole group that works through another add-on** (film editor, watermarks, 3D characters, 3D props, worlds and movements, studio packs,
  looking at 3D objects, models on this Mac) shows under "Not available" in the Permissions tab with the add-on it needs.
  It isn't under "More tools", and `load_tools` says it needs that add-on and to contact the app administrator.
- **A single tool that works through another add-on** (the drawing desk's ready-made shapes, the voice studio, Openverse,
  Wikimedia Commons) leaves the offer; the rest of its group stays.
- **Anything that still reaches a missing route** gets the contact-the-administrator answer (`AutopilotTools.api`), and the 3D
  page jobs say the same.
- `search_studio` lists only the sources that are there (`GET /api/search/sources`).
- The `autopilot_missing_group` test runs a studio with only this add-on and checks all of the above.

## Efficiency (2026-12-17, owner: "improve auto-pilot efficiency")

All of it is backward compatible: old chats, settings and saved videos work as before, and nothing new is on until it's used.

- **Guides for the writer:** Settings → Rules & prompts → *Always give the writer these guides* (at most 5 of the owner's
  guides, `writer_guides`). The writing model gets them, and the guides the chat read with read_guide, in its first
  request, each cut at about 30,000 characters; it never asks again for one it was given.
- **A found picture to a card in one call:** search results for a video carry each picture's card id or the exact
  `set_video_card {video_id, image_id}` call; set_video_card makes the card from the picture in that one call, and a new
  card with neither a picture nor Generate settings is refused with close Catalog matches.
- **check_built_video:** ffmpeg's facts about a compiled video; the prompt asks the model to quote its numbers.
- **build_status:** says when nothing is building and what to do next; the same answer twice says to stop checking.
- **Step by step:** `agents/steps/` (setup, audio, scenes, check), `GET /api/docs/agents/steps[/<stage>]`, the
  step_guide and start_video tools. The whole-document import stays.
- **Undo one message:** ↶ Undo under an owner message (and the model's `undo_turn`) puts back what Auto-pilot did for
  it. Revert still undoes the whole chat.
- **The chat list** is the side panel's Chats tab (＋ New chat is in the header too); the chat takes the rest of the page.

## Workflows (2026-12-19, owner)

- The Auto-pilot page has two sections: **Agent Chat** and **Workflows** (`/autopilot/workflows[/<id>[/diagram|chats]]`). Off until Site Settings → Auto-pilot → Workflows (or ⌘⇧U): a big feature is opt-in. Off, the section shows workflows but can't change or run them.
- A workflow (`user-data/autopilot/workflows/wf-….json`): run inputs, nodes (Start, steps, conditions) and links (yes/no from a condition; send-backs with a limit). Each step runs as a chat of its own with only its tool groups (`AutopilotToolOffering.offeredStep`), its models first (`AutopilotRouter`) and its guides; it ends with `finish_step`, checked against its output fields, nudged once, then the run stops at that gate. Steps after one node run side by side (`workflow_steps_at_once`, 1–4: one pool for all runs). A send-back starts at a condition (a must-fix alert otherwise); an optional input may come from a later step that sends back. While Workflows are off, workflows can be read but not changed, deleted or run, and the `workflows` tool group isn't offered.
- **Fresh reader** (2026-12-27, owner): a step with `fresh` and `one_by_one` (`AutopilotFreshReader`). Both video starters write the script, have it read line by line by a chat that hasn't seen the brief, and loop until one says OK or three rewrites are done. Its guide ships in `resources/guides/`; the owner's guide with the same id wins.
- Alerts (`WorkflowAlerts`): `must` ones stop Run, `should` ones are notes; on the cards, as dots on nodes and in the editor's panel.
- A run (`workflows/runs/run-….json`) keeps a copy of the workflow, each node's state, tries, chats and output, and its own log; the Chats tab shows the combined chat of all its steps and each step's chat. Steps that may build or delete wait for the owner's OK by default.
- The starter **Make a video** (`resources/workflows/make-a-video.json`) can't be changed or deleted: copy it.
- Page: `page/workflows-page.js`, `workflow-editor.js`, `workflow-diagram.js`, `workflow-panel.js`, `workflow-chats.js`, `workflows.css`. Design: `docs/creation-context/workflows-design-2026-12-19.md`.

