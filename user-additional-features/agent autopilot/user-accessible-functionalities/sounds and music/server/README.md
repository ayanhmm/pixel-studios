# Auto-pilot: sounds and music

Auto-pilot's "Sounds and music" tools: find and save sounds and music, make music beds and sound effects, set a project's sounds. Each is one studio route, but for sound_check (2026-12-21), which reads a video's whole sound and lists what's missing.

A folder taken away takes its tools with it: Auto-pilot isn't offered them, and Settings → Permissions lists the group under Not available.

## Classes

- `AutopilotSoundTools`: its tools, studio routes (`AutopilotTools.RoutePart`), plus sound_check.
- `AutopilotSoundCheck` (2026-12-21): sound_check: a video's music, voice volume, equaliser, auto-ducking, levelling and each scene's voice and sound effects (the video's own settings, else its project's), with what's missing and the tool that adds it. Reads the store under `Store.LOCK`; changes nothing.

## Depends on

The add-on's `tools` package; core `store` (Records, Store) and `addons.AddOns` (whether the voice studio is there).

## Used by

Nothing imports it: the studio loads it from `../addon.json`, and Auto-pilot (`tools.AutopilotToolOffering`) finds it as an `AutopilotTools.Part`.

## Tests

`test/java/AutopilotBuild.java` calls sound_check on the video it made (2026-12-21); `test/AutopilotTests.java` checks how tools are offered and run.
