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
