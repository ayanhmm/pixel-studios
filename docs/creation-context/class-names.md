# Class names (2026-12-17, backend refactor)

The owner's rule (2026-12-16): no short forms or acronyms in class names, unless the acronym is the usual name in its
field. Kept, on the owner's word (2026-12-17): JSON, HTTP, URL, API, LLM (`AutopilotLlm`), SFX and Sfxr (the voice
studio's sound effects and the retro sound maker it follows), ABC (the music notation), DAO (`store.dao`) and the
`Impl` ending of a service's implementation.

Only Java class names changed. Saved data, settings files, routes, add-on ids and folder names are the same, so old
projects and configs keep working (see the backward-compatibility rule in [rules.md](rules.md)). `addon.json`'s
`"server"` names the new class; nothing outside the repo names a class.

## Renamed

- **Auto-pilot:** every `Ap<Name>` is now `Autopilot<Name>` (`ApChat` → `AutopilotChat`, `ApLlm` → `AutopilotLlm`,
  `ApTurn` → `AutopilotTurn`, all its tool groups such as `ApBuildTools` → `AutopilotBuildTools`). Four differ:
  `Ap` → `AutopilotChats`, `ApCtx` → `AutopilotContext`, `ApChatCtx` → `AutopilotChatContext`,
  `ApDocFixes` → `AutopilotDocumentFixes`.
- **Core:** `U` → `Util`, `Req` → `Request`, `Resp` → `Response`, `ThumbRoutes` → `ThumbnailRoutes`,
  `ImportDocValidator` → `ImportDocumentValidator`.
- **Film editor:** `FilmDocCheck` → `FilmDocumentCheck`.
- **Tests:** `J` → `JsonValue`, `Ctx` → `TestContext`, `Env` → `TestEnvironment`, `Proc` → `Programs`,
  `Pub` → `PublishingHelp`, `Vid` → `VideoHelp`, `Gf2` → `GoldenF2Answers`. Three Auto-pilot test classes already
  had the new name of a studio class, so they end in `Tests` now: `AutopilotMemoryTests`,
  `AutopilotRouteToolsTests`, `AutopilotWarningsTests`.

Older notes (history.md, the code reviews, the plans) keep the old names: `grep` the table above to find the new one.
