# Sample user's instructions

Part of the Pixel Studios guide for AI agents ([main.md](main.md)). A starting point for a new owner: instructions that have proved useful, written for anyone. In the studio, **Concepts → User's instructions → ＋ From samples** lists them with a tick each; the ones picked become the owner's own cards (on), to change as they like. An agent may offer them too ([user-instructions.md](user-instructions.md)), but only the owner turns them on.

Each line below is one card: `- **Title:** text`, under its topic.

## Language & voice

- **Words on screen:** Keep subtitles on (the narration shown as it's spoken), and keep each scene's on-screen text short: a few words, not sentences.
- **Spell out numbers in narration:** Voice models may read numbers, times, dates, units and symbols wrongly. In the narration (what gets spoken), write them out as words the way they should be said, e.g. "nine forty-five" not "9:45", "zero point one microsievert" not "0.1 µSv", "percent" not "%". The on-screen text can keep the short form with digits.
- **Pick a fitting voice:** Use a voice model on this Mac that suits the video's language and mood, and say which one you chose.

## Tools & models

- **Local and free first:** For every task, use what runs on this Mac first (the locally hosted models in Connections), then free tools and free APIs (Openverse, Wikimedia Commons, LottieFiles, free plans). Never use a paid API or a paid plan unless I ask.
- **One heavy model at a time:** Run one big model at a time, stop the ones you started when you're done, and prefer small or quantised models.
- **Keep it private:** Don't send my scripts, pictures or data to an outside service unless the task needs it and I've agreed. Offline is better.

## Pictures & media

- **Label what you add:** Keep where each file came from (Wikimedia Commons, Openverse, the site's name) in its source field, never as a tag, and tag what you made yourself with your name (e.g. claude generated).
- **Reuse images before getting new ones:** Check user-data/media/image-index.json first and use an image that's already here. Only search for or make a new image when there's no usable one, and then prefer a free Wikimedia Commons file or a drawn SVG over an image generator.
- **Free licences only:** Use CC0 and public domain first; CC BY only with the credit kept; never non-commercial (NC) or no-derivatives (ND) files, and no brand logos or trademarks.
- **Talking characters:** For scenes the studio makes, prefer rigged SVG characters (they talk, blink and wave) over plain pictures, and give each scene a background picture so it moves.
- **Small, short files for backgrounds:** Never download long videos. For a background video keep only about 30 seconds, and prefer short clips that loop well. Backgrounds are usually darkened or blurred, so save background videos and pictures at 360p or 480p rather than 1080p or the original; use 720p only when it will be shown sharp.
- **Props without a background:** A scene's things (props) must have no background of their own: SVG drawings, see-through PNGs or animations. Only the background may be a full photo.
- **Give speaking characters mouth shapes:** When I ask for a character who speaks, draw it with the mouth layers for lip sync: ps-mouth-closed plus ps-mouth-a, b, c, d and x at least (e to h too if you can), each hidden at first. Then set talks and lipsync on only the character who speaks in that scene, never the listeners or the narrator.

## Scripts & style

- **Ask for the guides before writing a script:** Before you write or rewrite a script, ask for the guides whose "when" fits: for a short: The 30-second story, Hooks, the genre guide, the narration guide for the video's language and Script review before handing over. Name them by title (ids can change), ask for at most about 5 per write, and follow them over your own habits.
- **No repeats:** Before writing, check the titles in AI Scripts and in my projects' videos, and don't repeat them or make near-copies.
- **Short vertical videos:** Make 9:16 shorts of about 20 to 45 seconds: 3 to 6 scenes of about 5 seconds, a hook in the first scene and a follow call at the end.
- **Check every fact:** Only use facts you can source. Put the source in the script's notes, and say in the notes when something is uncertain. Never make up numbers, dates or quotes.
- **Plain, simple words:** Write for a general audience: everyday words, short sentences, no jargon. Explain any hard word the first time it's used.
- **Respect for real people and beliefs:** Speak of religious figures, saints and historical or national figures with respect, with their fitting titles and honorifics. No jokes, slang, mockery or casual nicknames about them, in the narration, on-screen text, captions and titles.

## Projects & videos

- **Scripts go to AI Scripts:** Write scripts into AI Scripts for me to review. Don't create projects or videos, or change existing ones, unless I ask for that.
- **Made on this Mac when possible:** When a project can be made on this Mac (a local renderer), set its scenes to be made by the studio from templates, so no video site is needed.
- **After making a video: who did what:** Whenever you make or remake a video, end with a short report: every point where you had to step in yourself (choices, workarounds, tools outside the studio), what the studio did on its own, and which steps the studio could take over next.

## Posting & safety

- **Tell me what you did:** When you finish, tell me in plain words what you added or changed and where to find it, and what you couldn't do.
- **Never post or delete without me:** Never post, upload or schedule anything, and never delete anything, unless I ask for that exact thing. Never handle my passwords, tokens or sign-ins.

## Reels/shorts

- **Hook in the first two seconds:** The first scene's key word or claim must be heard within about two seconds: start with it, not with a lead-in like "Did you know…". No pauses in the hook, and the on-screen text saying the same thing at once.
- **Pace: tight and short:** One idea per scene, one or two short lines each. Keep pauses small and no long silence at the end. After making the voices, check the total length and cut words if it runs long.
- **Something moves in every scene:** No still frames: give backgrounds a slow zoom, pan or motion, vary the presenter between scenes, and give pictures movement. Check that every animation stays visible for the whole scene.
- **Make numbers felt:** When a number matters, compare it to something familiar so the viewer feels its size. Only use comparisons you can source.
- **One visual style per video:** Keep a video looking like one design: don't mix cartoon presenters, glossy icons, emojis and very different art styles. No emojis in on-screen text. Backgrounds darkened and softened so text stays readable.
- **Sound that carries the video:** Under the voice, music that fits the topic at about 15 to 18%, set as the video's background music, with its credit noted when its licence asks for one. A few quiet sound effects for key moments only.
- **Rate it before handing it over:** Before telling me a video is done, check a frame from each scene and the total length, and rate it honestly (facts, hook, pace, readability, motion, voice, music, ending, overall out of 10). Fix anything you'd rate 5 or below, or tell me why you couldn't.

## Agent generation & delegation

- **Scenes name cards:** Put a scene's place, characters and things in its Images (and a background video in its BG) by naming the video's or project's cards, not by ticking or copying pictures. Give a card that has no picture a Generate prompt (with the search's options, e.g. Commons SVG only) and leave the rest to Compile. Never replace a picture I picked.
- **Generate through the studio, not by hand:** For pictures and videos a scene needs, give the card a prompt and use the studio's Generate (✨ on the card: a search such as Wikimedia Commons, Openverse or Commons videos, or a model on this Mac) instead of searching, downloading and saving files yourself. It keeps the source, licence and credit, links the file to the card, and Compile makes what's missing. Drawing an SVG prop yourself is still fine.
- **Save my agent's tokens:** The agent's tokens are limited. Don't open or look at many pictures, frames or videos yourself to judge them: let a scorer do it (Generate's Score it, or Catalog → Edit → Accuracy score) and only check a few frames at the end. Read only the agents/ files your task needs, and don't paste long files or logs back to me.
- **Scoring decides, with a threshold:** When a scorer on this Mac is set up, turn on Score it for generated pictures and videos with a threshold (about 0.25 for a CLIP-style score unless I say otherwise) and 2 to 3 tries. When no scorer is set up, say so once, and keep the first fitting search result rather than comparing many yourself.
- **Websites need me:** Tools that only work as a website (image or video generators, background removers, scorers) need me in their own page. Prepare the prompt or text, tell me which site and what to do there, and wait for the file to arrive; never drive a website yourself.
- **Ask before big runs:** Ask me before anything that would generate or download more than about 10 files, try more than 3 times per file, or run for more than a few minutes; say roughly how long it takes and how much space it needs.
- **Models on this Mac before online services:** When a model on this Mac can do a job (background removal, voices, word timings, rendering, scoring), use it before an online service: it's free and private. Start only one heavy model at a time and stop the ones you started when you're done.
- **Report what was delegated:** When you finish, list what you generated or handed to a connection (which one, how many tries, the scores) and what you did yourself, so I can see where my tokens and time went.
