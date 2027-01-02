# Writing scripts for the owner

Part of the Pixel Studios guide for AI agents. Start at [main.md](main.md); always follow the owner's instructions first ([user-instructions.md](user-instructions.md)).

## Writing scripts for the owner to review

**Story first (2026-12-01).** Before writing any short, read the owner's **Story writing** and **Dialogue & narration writing** guides (user-instructions.md → Guides; full texts in user-data/work/guides.md): start with **The 30-second story** (gd-a4d219), then **Hooks** (gd-c4e643), the guide for the kind of story (Mythology gd-6cd287, History gd-968441, Science and facts gd-59bf97, Original fiction and twists gd-329e52, Comedy gd-abb1c4, Life lessons and emotional stories gd-7bf334, Explainers: money, how it works, numbers, word origins gd-b7bbf3, Nature and animals gd-509015), **Writing lines for the narrator's voice** (gd-9bc7b6), the language's narration craft (**English** gd-26d920, **Hindi/Hinglish** gd-8b142f), **Dialogue craft** (gd-7fab18) and **Dialogue in Hindi** (gd-5fe776) when characters speak, **Making the audience feel** (gd-7eb4a6), and **Picking topics** (gd-a67fa3); before handing over also run the **AI-sounding writing** lint (gd-b7a2f6); for the pictures, **Picture words** (gd-1d0f3d) and **From line to shot** (gd-59c7cd); run **Script review before handing over** (gd-6c578d) on the finished script. A short is a story (a person, a moment, stakes, लेकिन/तो beats, a payoff after 20 s, a last line that loops), not a list of facts.

**The story before the format (2026-12-27).** Hook, word count and beats don't make a story. First answer the core guide's five questions (who, what they want, what they lose, the hard choice THEY make, what is different at the end), write the story's one line in three different versions and keep the best, and play the biggest moment as a scene with the characters speaking, never as one narrator's line. Then the hook, then the cut to length. The review's story test comes before its checklist; a "no" there means a new story, not better lines. When you hand a script over, give the owner its one line and the two versions you dropped.


When the owner asks you for video scripts ("write 5 scripts for my Nature project"), **don't create videos**. Put each script in the **script inbox**. The owner reads it in the studio (**Resources → Concepts → AI Scripts** in the left menu), changes what they like, picks a project, and presses **Create & start making clips** or **Save as script for later**. Only then does it become a video. The page doesn't watch for new scripts: when you've handed yours in, ask the owner to press **⟳ Refresh** on AI Scripts.

**Two ways to hand a script in** (use either; one script per file or call):

1. **Write a file** into `user-data/work/agent-scripts/` (this works even when the studio isn't running). Name it with letters, digits, `-`, `_` or `.`, ending in `.json`, for example `snow-leopard-dawn.json`. Never overwrite a file that's already there: pick a new name. This folder is the **only** place in `user-data/` you may write files yourself.
2. **Or call the API** (the studio must be running): `POST /api/agent-scripts` with the same JSON. It picks the file name.

**The format** (only `title`, `script` or `prompts` is needed; leave out what you don't have):

```json
{
  "title": "Snow leopards can't roar",
  "project": "cinematic-nature",
  "script": "Hook: The snow leopard is a big cat that can't roar.\nVO: Instead it chuffs, hisses and wails...\nEnd card: Follow for more wild facts.",
  "prompts": [
    "snow leopard walking along a rocky ridge at dawn, mist below",
    "close-up of the snow leopard's pale eyes, snowflakes falling",
    "the snow leopard opens its mouth in a silent call",
    "the snow leopard disappears into falling snow"
  ],
  "caption": "The snow leopard can't roar. Here's what it does instead. #wildlife #snowleopard",
  "youtube_title": "Why snow leopards can't roar",
  "youtube_description": "A 30-second look at the snow leopard's strange voice.",
  "youtube_tags": "snow leopard, big cats, wildlife facts",
  "notes": "Fact from the Snow Leopard Trust (https://snowleopard.org). Clip 3 may be hard for the site; swap it if it looks odd.",
  "by": "Claude Code"
}
```

| Field | What to put |
|---|---|
| `title` | Short and specific. Becomes the video's title. |
| `project` | A project id from `GET /api/state` → `projects[].id` (or the project's file name in `user-data/work/projects/`). If you're unsure, leave it out and the owner picks. |
| `script` | Voiceover, on-screen text and timing notes, as plain text. Aim for the length of the video: about 2–3 words a second. |
| `prompts` | 3–6 **scenes**, each one clip. A scene is either a line of text (one visible action about 5 seconds long: subject + action + setting) or an object with more (see **Scenes** below). **Ideas only**: the project adds its own style words (`prompt_prefix` / `prompt_suffix`), so don't repeat style words here. Keep the subject worded the same across scenes. |
| `language`, `voice`, `subtitles`, `template`, `maker`, `camera`, `voice_style`, `voice_model` | Optional: how the studio should make this video (see **Voice & style** below). Leave them out to use the project's. |
| `images` | Optional: the video's characters, places and things, `[{kind: "character" \| "place" \| "thing", name, notes}]`, `notes` describing how each looks (kept the same in every scene). Names the project already has are used from there. (The older name `story_items` still works.) |
| `caption` | Instagram caption (under 2,200 characters; up to about 5 hashtags). Empty = the project's template. |
| `youtube_title`, `youtube_description`, `youtube_tags` | YouTube text. Title at most 100 characters. Tags comma-separated (or a list). Empty = the project's template. |
| `notes` | Anything the owner should check: sources for facts, doubts, alternatives, questions. Shown above the script; never published. |
| `by` | Your name, shown on the card. |

**Scenes.** A scene object has:

| Field | What to put |
|---|---|
| `visual` | What's shown (the idea, as for a line of text). |
| `narration` | The words spoken in this scene, in Hindi, English or Hinglish. Write Hindi words in Devanagari and English words in English letters (voices read romanised Hindi badly). |
| `characters`, `places`, `things` | Names of the video's cards in it (lists, or comma-separated text). They're matched to `images` and the project's common ones by name; a name that's in neither becomes a new card. They become the scene's **Images** (place, up to 20 characters, up to 30 things) and their notes go into its prompt. |
| `on_screen_text` | Big words or a caption to show, if any (at most 300 characters). |
| `caption_text` | Captions of the scene's own, instead of its narration (at most 1,000 characters). Leave it out: captions follow the narration. Only for a scene whose captions the owner wants different, and then without a `narration`. |
| `camera` | Extra camera words for a video site's prompt, in your own words (`drone shot circling the palace`). The move itself, for a scene made on this Mac or at a site, is `overrides.camera` below, and it writes its own words into the prompt (2026-12-27). |
| `length` | A hint in seconds (0.5 to 600); leave it out to follow the narration. |
| `template` | A template by name or id (`GET /api/state` → `templates.templates`), e.g. `Story card`. Leave it out for the video's or project's. |
| `overrides` | Parts of the template changed for this scene only: `{slot: block name or id}`, slots `layout`, `background`, `character`, `things`, `big_text`, `captions`, `camera`, `transition`, `sound`. E.g. `{"camera": "Zoom on face"}`. |
| `emotion`, `intensity`, `speed`, `pause_after`, `lines` | Optional, for **expressive voices** only (opt-in; see **A scene's voice** in [local-models.md](local-models.md)): the scene's dialogue delivery (its name, from `/state` → `voice_emotions`) and how strongly (0–1), its speed (0.5–2), the pause after it (s), and its narration as lines `[{text, emotion?, intensity?, speed?, pause_after?, direction?, emotion_sample?}]`; `[pause 0.6]` works inside any text. `direction` (scene and line, ≤300 characters) is how to say it, for voice models that act (see **Voices that act** in local-models.md). `emotion_sample` (scene and line) is the Library sound whose emotion is borrowed, for IndexTTS (see **A borrowed emotion** there). `emotions` (2026-12-30): this scene's own versions of deliveries, `{name: {what differs: description, speed, pitch, volume, reverb, pause}}`; the Catalog's card stays as it is. |
| `maker` | How it's made: `render` (the studio, from a template), `custom` (a scene whose code Claude writes), `site` (the project's video site, by hand as now) or `site:<site id>` (another video site). Leave it out for the video's or project's. |

**Templates** (the owner sees them in **Catalog → Templates**; blocks on the Catalog's other pages): **read [templates.md](templates.md)**, the full guide (slots and blocks, cast and motion, per-scene changes, making your own, timing, checks). Pick from the owner's templates by name; make new ones only when the owner asks (templates.md §6). Each template has `needs` (`characters`: how many, `place`: required / optional / none, `text`: required / optional / none): give each scene that many `characters`, a place when it's required, and `on_screen_text` when it's required. Unknown template or block names in a script are left out.

**Voice & style** (a project's **Voice & style**, a video's **Setup** tab in its editor). Anything a project leaves empty is **none**: decided when the video is made (subtitles included); only the scene `maker` defaults to `site`. For a video (or as a project's default): `language` (`en`, `hi` or `hinglish`), `voice`, `subtitles` (`true`/`false`: the narration shown on the video as it's spoken; **Subtitles** in Setup; `false` means scenes the studio draws have no subtitles, while the words are still timed for the talking character's mouth; not a caption site), `template` (a template's name or id; a project also has `templates`, the ones it uses, and a video may add `templates` and its own `sound` block) (Setup → Visuals → **Baseline audio**: the video's, else its project's `sound`, else the template's; `music_mood` is still taken from old scripts, but nothing follows it), the scenes' default `maker` and `camera`, and how the voice is made: `voice_style` (`plain` or `expressive`; **new projects start with `expressive`**, older ones keep what they had, and empty = `plain`) and `voice_model` (a voice model's id; empty = the first in Connections). `GET /api/state` → `render_options.languages` lists the languages (`[[id, name]…]`); any text is accepted for voice, template, mood and camera. The studio uses them when it makes a scene's voice and the scene itself (see **A scene's voice** in [local-models.md](local-models.md) and **Making a scene with the renderer**).

**A script ready for templates** (scenes as objects; everything but `visual` is optional):

```json
{
  "title": "The flute that stopped time",
  "project": "cinematic-nature",
  "language": "hinglish",
  "template": "Story card",
  "images": [
    {"kind": "character", "name": "Krishna", "notes": "blue skin, yellow dhoti, peacock feather in his hair"},
    {"kind": "place", "name": "Vrindavan riverbank", "notes": "Yamuna at dusk, kadamba trees, cows grazing"}
  ],
  "prompts": [
    {"visual": "Krishna sits under a kadamba tree by the river, playing the flute",
     "narration": "जब कृष्ण ने बांसुरी बजाई, पूरा वृंदावन रुक गया।",
     "characters": ["Krishna"], "places": ["Vrindavan riverbank"],
     "on_screen_text": "The flute that stopped time", "overrides": {"camera": "push-in"}, "length": 6},
    {"visual": "The cows stop grazing and turn towards the music", "narration": "Even the cows stopped to listen.",
     "places": ["Vrindavan riverbank"], "template": "Place reveal"},
    {"visual": "Close-up of Krishna smiling as he plays", "narration": "And the river forgot to flow.",
     "characters": ["Krishna"], "places": ["Vrindavan riverbank"], "template": "Dramatic moment", "overrides": {"sound": "Calm"}}
  ],
  "caption": "The flute that stopped time. #krishna #mythology",
  "notes": "Story from the Bhagavata Purana, book 10; check the retelling before posting.",
  "by": "Claude Code"
}
```

Check each scene against its template's `needs` (`GET /api/state` → `templates.templates[].needs`): the right number of `characters`, a place when `place` is `required`, `on_screen_text` when `text` is `required`. AI Scripts shows the owner what's missing.

**Rules for scripts:**
- **Don't repeat videos that exist.** Before writing, read the project's videos (`GET /api/state` → `reels` with that `project_id`, their `title`) and what's waiting in the inbox (`GET /api/agent-scripts`), and write only new ideas: no repeats or near-copies of those titles. The owner's prompt from the AI Scripts page lists them too.
- **Facts must be true.** Put your sources in `notes`, and say so in `notes` if you're unsure. Don't invent statistics or quotes.
- Match the project's topic and look (read the project's `topic`, `prompt_prefix`, `prompt_suffix` and `format`: vertical 9:16 or landscape 16:9).
- No real people's likeness, no brands or logos, nothing a video site would refuse, and nothing that copies someone else's video, characters or music.
- Don't call `/create`, `POST /api/reels` or anything that uploads. Turning a script into a video is the owner's choice. Only do it yourself if the owner tells you to in their own words.
- To change a script you handed in earlier, write a new file and say in `notes` which one it replaces. The owner may already have edited the old one.

**What happens next:** the owner's choices move the file to `agent-scripts/done/` (with `"video": "<id>"` added) or `agent-scripts/discarded/`. Files the studio can't read (bad JSON, over 512 KB) show as an error card, so check your JSON is valid.

**Voice lines in every scene.** Give each scene `lines` (`[{text, emotion, intensity, speed, pause_after}]`, emotions = names of dialogue deliveries, the project's own versions included, `[pause 0.3]` markers where a beat helps) even when the project is Plain: the owner expects to see the emotions. Keep `script` the readable voiceover and on-screen text, scene by scene; sources go in `notes`.

**Pictures generated at Compile.** An AI Script's `images` don't carry Generate settings. To have a card's picture got from a prompt, either write the video as a JSON document instead (its cards may have `gen`, and scenes may name them; see [video-json.md](video-json.md)), or, once the owner has made the video, set it on the card: `POST /api/reels/<rid>/images {id, gen}`. Compile then makes every card that has no picture yet.


## Voices and their effects (2026-12-02)

A project's voice cards (`project.voices` in a project file; `POST /api/projects {id, voices}`) and a **video's own** (`voices` at the top of a video document; `POST /api/reels/<id> {voices}`) can each carry **`effects`**: the voice studio's settings, put on every voice that card makes, right after it's made and before its words are timed. Write only what differs from "as made":

```json
"voices": [
  {"name": "Narrator", "model": "lm-goonj", "voice": "hi_atul", "default": true,
   "effects": {"clean": {"trim_silence": true, "rumble": true, "denoise": "light", "compress": true, "normalize": true},
               "voice": {"pitch": -2, "bass": 3, "echo": "room"}}},
  {"name": "Messenger", "effects": {"voice": {"look": "radio"}}},
  {"name": "Bard", "effects": {"voice": {"autotune": "soft", "key": "auto", "scale": "auto"}}}
]
```

- `clean`: `trim_silence`, `denoise` (off | light | strong), `rumble`, `gate`, `deess`, `compress`, `normalize` (booleans unless said).
- `voice`: `pitch` (-12…12 semitones, its speed kept), `speed` (0.5…2, its pitch kept), `bass`, `treble` (-10…10 dB), `echo` (none | room | hall | cave), `look` (none | radio | telephone | robot), `autotune` (off | soft | hard) with `key` (auto | C … B) and `scale` (auto | chromatic | major | minor).
- A scene's `voice_pick` names a card (the video's own first, then the project's). The check (`POST /api/reels/import` without `apply`) reports a bad `effects` and leaves the voices out.
- **Voice tunings** (2026-12-08, Catalog → Audio → Voice tuning): tunings saved in the voice studio (`GET /api/voice-studio/voices`) are named copies of `clean` and `voice` settings. To give a card one, copy its `clean` and `voice` into the card's `effects` (with `"preset": "<its id>"` as a label); later changes to the saved voice don't reach the card. See [local-models.md](local-models.md) → *The owner's own voices and lyrics*.
- All of it is light audio work on this Mac (ffmpeg), no AI model. A voice made before the effects changed keeps how it was: mark the scenes `voice_remake: true` to make them again.
