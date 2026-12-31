# A scene's voice

Makes the spoken voice of a scene on this Mac, or takes the owner's own recording, and works out when each word is said.

## Classes

- `Voice`: the way in.
- `VoiceMaker`: makes a scene's voice.
- `DeliverySample`: a short line spoken in one dialogue delivery, to hear it; nothing is kept.
- `VoiceSampleSaving`, `VoiceSampleValidator`: making a voice sample from a Library sound (its part is cut out and kept), and what is wrong with one as sent.
- `VoiceLines`: the lines to speak.
- `VoiceMore`: several voice pieces in one scene.
- `VoiceTiming`, `VoiceRetime`, `SpeechAlign`: word timings, timing again and uploads, matching words to speech.
- `VoiceEffects`: a voice card's effects.
- `ProjectVoices`: a project's voices.
- `OwnVoice`: the owner's own recording.
- `VoicesNeeds`: what this package needs from others; `app.Main` fills it in.

## Depends on

`addons`, `ai`, `catalog`, `catalog.api`, `config`, `http`, `store`, `store.dao`, `util`, `voices.api`.

## Used by

`app`, `imports`, `projects.service`, `projects.validation`, `scenes`, `scenes.validation`, `videos`, `videos.service`, `videos.validation`, `web`. Add-ons: `addons.voicestudio`.

## Tests

Unit tests: `src/test/java/pixelstudios/voices/`. API tests: `src/test/java/pixelstudios/web/voices/`, and `src/test/java/pixelstudios/web/connections/` (`LocalVoiceTests`, `LocalHeardTests`, `LocalMixTests`).
