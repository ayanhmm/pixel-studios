# The add-ons of Pixel Studios: why each exists and what to copy

Each entry: **Why** (what led to it, with the owner's words where we have them), **Useful for**, **Worth copying** in another app. Parts inside add-ons are in [add-ons-parts.md](add-ons-parts.md). The rules for building one are in [add-ons.md](add-ons.md); each add-on's own `README.md` has its files.

All are in `user-additional-features/`. "Alone" means `start.sh` runs it without the rest.

| Add-on | In a line | Since | Alone |
|---|---|---|---|
| Voice studio | Record, clean and change voices; effects and music | 2026-12-03 | yes, 8791 |
| Drawing desk | Draw pictures with moving parts | 2026-12-03 | yes, 8792 |
| 3D player | Play 3D models in scenes; holds the 3D makers | 2026-12-03 | yes, 8793 |
| Open APIs | Free online libraries, searched in the app | 2026-12-03 | no |
| Agent autopilot | Everything an AI agent needs, and the in-app one | 2026-12-03 | yes, 8771 |
| Publishing | Post to Instagram and YouTube | 2026-12-04 | no |
| Watermarks | The user's own marks on videos | 2026-12-04 | no |
| Film editor | A timeline editor for finished videos | 2026-12-08 | yes, 8790 |
| Cover maker | Thumbnails from the video itself | 2026-12-09 | yes, 8788 |
| Locally hosted models | Tools and models on this computer | 2026-12-13 | no |
| Online models | Models at a company's computers, with a key | 2027-01-01 | no |
| Semantic search | Search by meaning | 2026-12-13 | no |
| Smart overlays | Quizzes, charts, maps, timelines, comics | 2026-12-13 | no |
| Motion effects | Letters, lines, shapes and paths that move | 2026-12-15 | no |
| Video styles | Whole looks for scenes (Silent Film, Paper Cutout Puppet, Limited Animation, Pixel Art, Minimal Counter Story, Stick Figure Story, Sketch Note, Whiteboard Explainer, Colored Shadow Puppetry, Stop Motion Play, Woodcut Print, Dark Pixel Grunge) | 2026-12-27 | no |
| Studio packs | Ready things to take, and share | 2026-12-24 | no |
| Dev test studio | Test cases an agent or a person can follow | 2026-12-27 | no |
| Audio bridge | A song's beats, and videos cut to them | 2026-12-30 | no |

## Voice studio
- **Why:** made voices sounded flat ("all are kinda mid and emotionless/bland"), and he wanted to record his own: "voice over opens a new pop up - voice studio - it should allow user to record voice live and give various editing options" (2026-12-02). With the drawing desk it was the first thing moved out of the core, because not every user needs it.
- **Useful for:** recording take by take, joining and splitting, cleaning with one click, changing pitch or room, autotune that finds the key itself, saved own voices, lyrics timed to the voice, sound effects made from sliders, music beds from a mood or written notes (ABC), and an equaliser for a voice, a sound or a whole video.
- **How it grew:** effects per take, then editing any existing or generated voice, effects on voice cards, music beds, equaliser with saved settings, then a redesign into tabs because "very much information is thrown at the same time" (2026-12-25).
- **Worth copying:** one big obvious button for the main act; hear before saving; good defaults in one click; only light ffmpeg work, no model; effects kept, with a warning, when the add-on is missing.

## Drawing desk
- **Why:** pictures drawn by typing code looked "kinda bad and mid", free online ones didn't fit, and characters had to move. The desk lets a person make and fix them, and lets agents reuse pieces. "drawing desk and the voice studio, and their associated features, along with their ui files, lets move them to a new folder" (2026-12-02).
- **Useful for:** characters from a simple or a jointed skeleton, objects, whole scenes with moving parts, faces with expressions and mouth shapes for speech, held things, variants, changing any drawing later.
- **Ready-made shapes** are packs of files anyone can add, each with a description, so both people and agents find a wheel or a turban instead of drawing it again.
- **Worth copying:** named layers from a list of allowed names; "edit selected layer" and "dim the others"; a fill tool; one step forward or back; packs as plain files read when the desk opens; the user's saved pictures as building pieces.

## 3D player
- **Why:** he wanted 3D characters and asked where they'd live. Two add-ons came out of it: playing models and building them. "okay then lets keep the 3D image compatebility as a separate user additional feature" (2026-12-03). He later had the maker moved inside the player, since it can't work without it.
- **Useful for:** any `.glb` in a scene, moved by the same kind of movements as drawn ones, talking and blinking, seen from any angle.
- **Holds:** the character maker, blocky characters and world, 3D scenes (2026-12-26: a cast in a town, with camera cuts), movement maker, two prop makers.
- **Worth copying:** a model is just a kind of picture with a poster, so every page already knows it; three.js runs in the page and in the renderer; old scenes stay the same without it.

## Open APIs
- **Why:** "any open source website/api that has loads of free to use svgs that we can connect here" (2026-11-27). Later he wanted no such code in the core: "no i donot want you to keep any part of the open apis inside the app itself" (2026-12-03).
- **Useful for:** pictures, sounds, videos and animations with safe licences, found and saved without leaving the app, with their credit.
- **Worth copying:** three levels, each a folder that can go: all APIs, one API, one thing it offers. A new API is a new folder. A `＋` box tells users the administrator can add more.

## Agent autopilot
- **Why, first:** "the ai agent instructions - the one required by an agent to operate the website" as an add-on (2026-12-03), first called Agent Compatibility, renamed by him.
- **Why, later:** "integrate a auto pilot mode to the website" (2026-12-07): enter a key for any AI model, tell it what you want, and it uses the studio's own tools to do it, so no outside coding agent is needed.
- **Useful for:** scripts, characters, whole videos from one sentence, fixing reviews, tidying the Catalog, workflows, and letting Claude and others use the studio over MCP.
- **Worth copying:** nearly all of it; see [ai-and-agents.md](ai-and-agents.md).

## Publishing
- **Why:** he wanted to post and see numbers from one place, for several accounts, one set per project. It moved out as many users only make videos: "without messing with the buttons, why can we not simply show the 'contact admin' message?" (2026-12-03).
- **Useful for:** Reels and Shorts, thumbnails, scheduling, numbers, sign-in checks, a guide for connecting each platform step by step.
- **Worth copying:** one folder per platform behind one shared contract; official APIs only; what was posted stays on record without the add-on; tests use stand-in servers and never post.

## Watermarks
- **Why:** he asked for "option to add your own watermark" (2026-11-26) and later for it as an add-on. He chose: "Build without it: you still get the video, with a clear warning that it has no watermark" (2026-12-03).
- **Useful for:** pictures or text as marks, in folders, placed for every video shape, for a project, a video or one clip, or as a layer in a template.
- **How it changed:** styles, colours and nine places to press, seen on a picture, light and dark (2026-12-26).
- **Worth copying:** made in one place, picked everywhere else; place dragged on the real preview; the maker sits in Workshop and is also reachable from the work.

## Film editor
- **Why:** "lets add the real video desk named 'film editor' to the website … with allowed stand alone launching" (2026-12-07). Making a scene and finishing a video are different jobs.
- **Useful for:** trimming, moving and layering clips, voices, sounds and music on tracks; a voice running on into the next scene; keeping versions; editing any files alone.
- **How it changed:** no overlapping pieces; push others aside instead of refusing; symbol top bar; add list as a ＋ pop-up; short right-click menus with sub-menus; settings on two sides.
- **Worth copying:** the edit is a list of steps kept apart from the original, so nothing is lost and both versions can be used.

## Cover maker
- **Why:** "cover maker: built from the video's own frames, characters and title, using the template system" (2026-12-09).
- **Useful for:** thumbnails in several sizes for each platform, several covers per video, cover templates, characters with a chosen look, pose and angle, or your own picture.
- **How it changed:** first a plain form ("very bad improve it"), then cards and a big preview, a "who" dropdown, then the same maker in the video, the project and Workshop; then templates pressed as pictures, and empty places pressed on the cover itself (2026-12-26).
- **Worth copying:** made from what the item already has; templates of one's own; one piece of code in three places.

## Locally hosted models
- **Why:** he wanted free, private tools on his Mac without tying the app to any: "i want user to be able to add his own models in the future" (2026-11-27), and "we cannot make it work only for a set of tools". It left the core so only the common code to ask a model stays there.
- **Useful for:** voices, word timing, drawing scenes into video, pictures, scoring, cutting out backgrounds.
- **Worth copying:** the app knows **roles**, not products; each model has a folder, a small host and a manifest; started on demand, stopped when idle; Test makes a real sample; another way for Windows.

## Semantic search
- **Why:** Auto-pilot was sent long lists on every step and still picked poorly. Searching by meaning gives it (and people) the few right things. He wanted full choice: "he can choose images, inside images, he can choose tags/names/desc/etc" (as noted in [../features.md](../features.md)).
- **Useful for:** finding things by what they are; smaller prompts; fewer duplicate drawings.
- **Worth copying:** a small model read once per item, the index on disk, only changed items read again; ordinary word search when it is off, with a note saying so.

## Smart overlays
- **Why:** he asked how to make "New kinds of videos: for example explainers with charts, quizzes, comics-style panels, maps and timelines" (2026-12-09).
- **Useful for:** teaching, news and facts, where a number or a map says it better.
- **Worth copying:** each kind is a folder; up to three per scene; every step can land on a spoken word; drawn from settings, so an agent can write one.

## Motion effects
- **Why:** scenes felt still. He liked what web animation libraries do and wanted them as an add-on more effects can join later.
- **Useful for:** titles that arrive letter by letter, underlines and circles drawn like a pen, shapes that melt, curved paths.
- **Worth copying:** built ourselves from the ideas, not the code; every effect starts at None; the same result every time it is rendered.

## Video styles
- **Why:** he wanted scenes that look made in one style from start to finish, "old" film, paper puppets and more, picked once for a project or video and changed per scene (2026-12-27).
- **Useful for:** a channel with its own look; a story told like a silent film or a puppet show.
- **Worth copying:** starts at None; a style is only settings plus a look drawn from time and a fixed seed, so preview and export match; a project's new style reaches only new videos; captions and mouths stay smooth while the rest moves in steps.

## Studio packs
- **Why:** "currently we have so many resources like guides, prompts, images, audios … I think we should make them available for public use as well, since they have been created by us only" (2026-12-24). He chose the name.
- **Useful for:** a new user starting with good content; moving things between computers; sharing one's own, workflows included.
- **How it changed:** by kind at first, then **by theme** ("I think it's better if we keep them theme based"); preview before taking; search and filters like every page; a check that only your own things go in.
- **Worth copying:** never overwrites; marks where a thing came from; brings what it needs (a template brings its movements).

## Audio bridge
- **Why:** the owner's spec of 2026-12-30: find a song's beats, check them by ear, cut a video's scenes to them, and put a sound, an action or a camera move on a beat, in 2D and in 3D, with the studio's own code only.
- **Useful for:** music videos and reels where the cuts land on the beat; a sound or a character's entrance on a strong beat.
- **How it works:** the beats are found in Java from the song's sound (no model, no library), kept per sound, and checked by ear in the Beats tab with a click on every beat. A video cut to a song keeps only ordinary things: scene lengths, the video's music, and each scene's `time_marks`, which the core reads as moments (`mark:beats:<n>`). So a studio without the add-on plays and builds it exactly the same.
- **Worth copying:** a confidence the person can see ("The beat is clear" or "Check these by ear"); everything it changes undoable and nothing saved until Use; marks kept on the scene, not in the add-on, so the add-on can be taken away.
