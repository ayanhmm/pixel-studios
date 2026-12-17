# Step 2 of 4: Audio

Music, sound effects and voices, before the scenes, so each scene can be timed on its words.

## What this step sets

1. **Background music.** One Catalog sound for the whole video (`audio.tracks`, or the project's background audio). Search by mood: `GET /api/search?q=calm piano&source=audio`. Keep it under the voice: volume about 10 to 20 (of 100). Note its **licence and creator**: they go in the credit.
2. **Sound effects.** Pick them now and place them in the scenes step: a scene's `sfx: [{audio, when: "word:3" | "start", offset?, volume?}]`. A few that help, never one on every line.
3. **Voices.** The project's voice cards speak the narration. With more than one, a scene names one with `voice_pick`. The words become voice clips at Compile (or now with `POST /api/reels/<rid>/clips/<cid>/voice` once a scene exists).
4. **The credit.** The video's `credit` (or the project's) names every sound that has a licence, creator or credit line, and the voice models when their licence asks for it. Write it now so the last step only checks it.

## Rules

- Only Catalog ids from a search or `/state`; never a made-up id.
- Music never drowns the voice: if a scene has no voice, music may be louder there (`volume` per scene).
- No sound with an unclear licence when an open one fits.

## Done when

The music, the effects you plan to use, the voices and the credit are set. Then ask `steps/scenes`.
