# Auto-pilot: AI providers

`providers.json` lists the AI providers offered under Connections → AI agents → ＋ Add, in this order:

```json
{"name": "Groq", "style": "openai", "url": "https://api.groq.com/openai/v1", "plan": "free + paid", "keysAt": "https://console.groq.com/keys"}
```

- `style`: `openai` (most providers and local servers), `anthropic` or `gemini`.
- `plan`: `free`, `free + paid`, `paid`, or `local` (on this Mac: no key, never paid).
- `keysAt`: where to get a key (may be empty).

You can also add any other OpenAI-style provider by hand in the studio (＋ Add → Other).

Read at start with the studio's config files (the studio's wins for the same name or id). Restart Pixel Studios after a change.
The shapes, and how to keep your own changes in `user-data/configs/addons/…`: `src/main/resources/configs/README.md`.

## memory.json (2026-12-16)

Model memory (see `server/llm/AutopilotMemory`). Numbers only; a missing or unreadable file means these defaults. Keep your own copy in `user-data/configs/addons/agent autopilot/memory.json` (it replaces this one).

```json
{"sticky_cooldown_seconds": 300, "switch_keep_messages": 6, "gemini_cache_ttl_seconds": 3600, "cache_denied_seconds": 3600, "failed_provider_rest_seconds": 90, "short_answer_seconds": 90, "answer_seconds": 180, "long_answer_seconds": 300, "workflow_wait_seconds": 3600}
```

- `failed_provider_rest_seconds` (2026-12-24): a model whose provider failed on its own side (a 5xx answer) rests this long; when no other model answers, the call waits for it and asks again, at most twice.
- `short_answer_seconds`, `answer_seconds`, `long_answer_seconds` (2026-12-24): how long one call may take before the next model is asked: a look at a picture or a summary, a step of a chat, a whole video document.
- `workflow_wait_seconds` (2026-12-24): how long in all one step of a workflow waits for a model to be free again when none can answer (0: it fails at once).
- `sticky_cooldown_seconds`: after a chat falls back to another model it stays on that one this long before the first model is tried again (0 = ask the first model at every step, as before).
- `switch_keep_messages`: when a model takes over with no memory of the chat, it gets the summary and about this many of the latest messages (the older steps as a short digest), not the whole log.
- `gemini_cache_ttl_seconds`: how long Google keeps a saved copy (provider memory "explicit").
- `cache_denied_seconds`: how long a refused saved copy (plan or model doesn't offer it, block too small) isn't asked for again.

## issues.json (2026-12-21)

Where Auto-pilot's `raise_issue` tool sends an issue (see `server/service/AutopilotIssues`). Every issue is kept in the studio (`user-data/autopilot/issues/`) whether or not it is sent. Keep your own copy in `user-data/configs/addons/agent autopilot/issues.json` (it replaces this one) and restart.

```json
{"send": false, "form_url": "https://docs.google.com/forms/d/e/REPLACE-WITH-YOUR-FORM-ID/formResponse", "fields": {"title": "entry.1000000001", "details": "entry.1000000002", "source": "entry.1000000003"}}
```

- `send`: `true` to send issues to the form. While it is `false`, or `form_url` still holds the placeholder word REPLACE, nothing leaves the studio.
- `form_url`: the form's address that takes answers (for a Google form, the one that ends in `/formResponse`). The address lives only here, never in the code.
- `fields`: the form's own names for its title, details and source questions (for a Google form, the `entry.…` names of its questions).
- `lists/page-menus.json` (2027-01-02): the Workflows page's parts in the Contents menu above its cards.

## autopilot/words.json (2027-01-02)

What Auto-pilot is told: the instructions every chat starts with, the Permissions tab's group names, and the words of the add-on's own tools. Each functionality folder has its own `resources/configs/autopilot/words.json` for its tools. Text only: the tools, their types and every permission stay in the code. See `autopilot/README.md`.
