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


## Make all voices (2027-01-01)

- `VoiceJobs`: the queue kind `scene-voice`. `plan` lists the scenes whose voice is missing or out of date (no voice yet, marked Needs remake, its recording gone, its words changed; a scene with no words, with its voice left out, or with an uploaded or recorded voice is left alone), per connection with lines, rough time and the service's price. `queue` puts one job per scene in its connection's line; `pause`, `resume`, `cancel` and `progress` work on the video's jobs together. A job drops itself when its scene was deleted or its voice became up to date, and always speaks the words as they are when it runs.
- `VoicePieces`: each finished line is kept as soon as it is made, keyed by everything sent for it (words, voice, model, style, speed, emotion). A kept line is used only while all of that is the same; a changed line is made again alone. A scene marked Needs remake uses only lines kept since it was asked for. Lines no scene needs are swept at start.
- `VoiceMaker` asks `ai.Limits` before each online line and tells it after; a refusal from the service (429) is read as for the minute or for the day. Only queued work (`_queued`) is answered with the refusal; Compile and the Voice tool keep their own behaviour.
