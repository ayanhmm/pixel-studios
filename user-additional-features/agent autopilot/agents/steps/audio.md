# Step 2 of 4: Audio

Music, sound effects and voices, before the scenes, so each scene can be timed on its words.

## What this step sets

1. **Background music.** One Catalog sound for the whole video: its **Video music** (`background_music: {id, volume, fade_in, fade_out, from?, to?, loop?}`; `from` and `to` pick the part of the song, `loop: false` plays it once), or the project's background audio. Search by mood: `GET /api/search?q=calm piano&source=audio`. Keep it under the voice: volume about 10 to 20 (of 100). Note its **licence and creator**: they go in the credit. **One long voice, more music or another sound over the whole video** goes in `audio.tracks` beside it (up to 8: `{id, volume, start, end, offset, fade_in, fade_out, loop, voice?, sfx?}`; the card's Other audio). Set `voice: true` on a voice, so Auto-ducking lowers the music under it, and send the whole `audio` (its other tracks and `clip_volume` too). With a long voice, also set the video's `scenes_silent: true`: its scenes' own voices are then neither made nor heard, and their words stay for the script and subtitles (which follow the scenes, not the long voice's timing). `false` lets them speak again.
2. **Sound effects.** Pick them now and place them in the scenes step: a scene's `sfx: [{audio, when: "word:3" | "start", offset?, volume?}]`. A few that help, never one on every line.
3. **Voices.** The project's voice cards speak the narration. With more than one, a scene names one with `voice_pick`. The words become voice clips at Compile (or now with `POST /api/reels/<rid>/clips/<cid>/voice` once a scene exists).
4. **The credit.** The video's `credit` (or the project's) names every sound that has a licence, creator or credit line, and the voice models when their licence asks for it. Write it now so the last step only checks it.

## Rules

- Only Catalog ids from a search or `/state`; never a made-up id.
- Music never drowns the voice: if a scene has no voice, music may be louder there (`volume` per scene).
- No sound with an unclear licence when an open one fits.

## Done when

The music, the effects you plan to use, the voices and the credit are set. Then ask `steps/scenes`.
