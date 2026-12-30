# src/main/resources/configs/options

Lists of choices the studio offers, read when first needed.

- `render-options.json`: the suggestions for voice, template, music mood, camera and the like in a video's settings (any text is allowed, so new ones need no code change). Read by `scenes/Scenes.java`.
- `sound-triggers.json` (2026-12-11): trigger words in English and Hindi for kinds of sound effect (a conch, bells, a war drum…), with the level suggested for each; a sound effect whose name, aliases or tags name one gets its words. Read by `catalog/SoundTriggers.java`.
- `voice-directions.json` (2026-12-29): an emotion and its intensity in plain words ("Say it sadly.") for voice models that take written directions; three phrases per emotion, for a low, middle and high intensity. Read by `voices/VoiceActing.java`. A scene's or line's own direction always wins.
