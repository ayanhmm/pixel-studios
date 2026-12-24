# Review of 2026-12-24: Auto-pilot and workflows first

The owner's ask: review the code and the screens, test everything, fix what doesn't work, and above all make Auto-pilot and the
workflows produce good videos on their own, "currently, they are not doing that".

How it was done: the code of Auto-pilot, its workflows, imports and the sound mix was read; the videos Auto-pilot had already
made were looked at frame by frame; every page was opened (errors, broken pictures, overflow); the full test suite was run; and
real workflow runs were made in the studio with free models only.

## What made the videos bad, and what was done

| # | What was wrong | Fix |
|---|---|---|
| 1 | The ready-made shapes had no clothes, hair or places for old India, so Shravan Kumar wore a T-shirt, trousers and black shoes, and a "Gurukul ashram" was two empty hills | Two new shape packs, `ancient-india` (32 pieces) and `ancient-india-places` (21) |
| 2 | Models were told only that a character's `pieces` are "a list": a free model glued a piece's fields into one text, or sent `"colors": 7`, which was ignored, so nothing was recoloured | Each field of a piece is described (`AutopilotTools.listOf`); colours are short texts (`#old>#new`); unreadable ones are refused; `skin` colours the whole body alike |
| 3 | A character was saved as one black shape (its colours in an attribute no browser knows) and used in videos | `DrawingCheck`: refused when drawn, marked on the card, refused in a draft and before a build |
| 4 | Music written as `{"audio": id}` was lost without a word, a sound with nearly the right name was left out | Read, or said; the near name is used and noted |
| 5 | A video could be built in silence under the voice | `build_video` asks for music first (`anyway: true` builds without) |
| 6 | With auto-ducking, about 1 mix in 15 lost its music once the voice had ended (an ffmpeg timing fault) | Every track is padded past the end: 0 of 480 runs |
| 7 | A run stopped at the send-back limit and never gave a video; the Write step wasn't told why its work came back; the Build step lacked the tools to put things right | `at_limit: "go on"`, the reason in the brief, the tools added; a check after the build in both starters |
| 8 | The plan was a few words ("scenes, cast, places"), without a hook or narration | Plan reads the story guides and writes the story line, every scene's narration line, the cast's looks, the places |
| 9 | One 502 from a provider ended the whole run | Waited for and asked again (twice at most) |
| 10 | Every step asked the model once more only to say goodbye (24,000 tokens, up to 100 s) | A step that handed over its result is done, unless the checks still find something |
| 11 | Characters' moves given by name, and things placed off the top of the screen | Turned into the real move ids; kept on the screen |
| 12 | A run that failed at a gate was described as "nothing shows it failing" | Its digest gives the reason |

## Second round, the same day

The first video a workflow wrote to the end (47 s instead of 30, people drawn half size, smiles in a sad scene) showed the next faults. Each is fixed; the details are in [history.md](history.md) ("Review, second round"):

- only the thing shrinks when a person and a thing overlap; a draft's answer counts its spoken words and seconds;
- both starters ask for 55 to 65 words, the turn of the story shown, mood faces and one size for grown people, and Review refuses the rest;
- a step waits for a free model instead of failing; Review can look at a video's own cards.

**Two things to know.** The test counts reported on 2026-12-24 as "all 166 groups" left out 11 of the 177 groups by mistake; those 11 were run afterwards, found three faults (fixed in 9e13da79) and pass. And a whole run with these rules, review and build included, is not proven yet.
