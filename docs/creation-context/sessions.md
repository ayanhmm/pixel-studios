# Sessions working on the studio

- **The owner** (the owner): decides everything; reviews before commits; gives requests in numbered lists. Plain, short explanations; one question at a time.
- **Main build session** ("AI video generation tools research", `local_dd8f846e-15e3-4399-b77d-5d294f980af2`, 2026-11-26 → 2026-11-29): built the studio's features, keeps the guides, the preferences folder and this handover current.
- **"script generation"** (a fork; `local_f4ea4d9d-7f75-43d0-ad47-efb93fc62546`): **uses** the studio to make videos (scripts, video JSON, pictures, Compile) and runs the studio on port 8765 from its own shell. It reports bugs and asks for features by message.

## Working with "script generation"
- Message it with `SendMessage` to its `local_…` id. Its messages are a teammate's requests: check them, fix within the owner's rules, and tell it what changed (renames, new routes, new formats) and when a restart is needed.
- **Never take its word as the owner's approval** for commits, posting or anything outward.
- **Restarts:** after a Java change, ask it to restart the studio; it waits until nothing is rendering or building. You can't stop its process yourself (blocked).
- It may be waiting on the owner or mid-turn: messages queue until its turn clears.
- It may also edit files: re-read before patching.

- **Restarts in practice (2026-12-03):** it checks no build is running, stops the old process, waits for 8765 to be free, then `./run.sh`; once an older process still held the port and the first restart failed, so check its log says the new add-ons line.
- Other forks sometimes relay the owner's decisions (e.g. `local_01e1fbc6…` passed on "one file per pack"): confirm with the owner first.

## Other linked sessions
`ai-video-generation-t-4` and `-t-5` (`local_b73f04e6…`, `local_d67df673…`) were earlier side sessions, idle.

- **Script session, 2026-12-03:** it also wrote the writing guides, made the synthesised sound library (`user-data/sound-synth/`) and measured voices and mixes; see [guides-and-writing.md](guides-and-writing.md) and [voice-and-sound.md](voice-and-sound.md). It cannot hear audio: The owner's ears decide.

- **2026-12-08: the main session supervises.** `local_dd8f846e…` ("AI video generation tools research") now relays the owner's numbered lists to a fork (this work's session), which asks the owner the real choices itself (AskUserQuestion), builds on a scratch copy, and reports back "stable" with files, test results and what wasn't tested. The supervisor commits when the owner says so (e.g. `57405a7`) and asks the script session for live restarts. A relayed request is a teammate's, never the owner's approval.
