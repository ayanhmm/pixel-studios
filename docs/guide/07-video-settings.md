# Project defaults, editing, scheduling, thumbnails, voices and sound

## Default settings in a project

A project's page has tabs along its top: **Videos** (its videos, with the player), **Default settings**, **Branding** (crop, formats and watermarks), **Components** (sub-tabs **Images**, **Videos** and **Audio**; 2026-11-30) and **Prompts** (called User instructions until 2026-12-19; its address is the same). Its **Components → Audio** lists the sounds from Catalog → Audios this project uses (**＋ From your audio**, ▶ to listen, ✕ to take one off): **Default settings → Sound** lists them first for its music in turn. Switching tabs keeps anything not saved yet. Its top card shows its name with **＋** (a new video) and **Edit project**; open it for the description and a short list: **Made by** (its site, or *On this Mac, by* a local renderer, with its plan or note), **Shape**, **Publishes to**, and for a clipping project where its long videos come from and its credit and length (else **Every prompt**, the words added to each prompt).

**🎙 Voice studio, and a scene's voice three ways (2026-12-02):**
- **A scene's Voice studio** (2026-12-30) starts with the voice the scene has: ▶, its length, how it was made and **Needs remake**. Under it:
  - **Edit this voice** (one button since 2026-12-31) opens the voice studio here with this voice in it: trim, clean, change how it sounds, add sounds and finish are its own tabs. It works on any voice: made by a voice model, uploaded or recorded. Save there and the result is the scene's voice (the one before goes to Recently deleted). The **?** beside it links to **Setup → Voice**, where a voice card's Effects go on every voice made with it, for the same effects on every scene.
  - **Replace it**: **✨ Generate** (a voice model speaks the words), **⬆ Upload** (a voice file from your Mac) or **🎙 Record** (record a new one). Making a voice again after you edited, uploaded or recorded it asks first: it starts from a fresh one.
- **Its side menu** (2026-12-26): **Recording**, **Clean**, **Voice**, **Sound effects** and **Finish** are symbols down the left, as in the template editor. Hear the result and Voice details stay below, whichever is open.
- **The voice studio** (a scene's Voice studio → Record or Edit this voice, or Catalog → Audios → ＋ Add audio → 🎙 Voice studio): press the red button (or R) to record a take, with a 3-2-1 count-in, a level meter (red when it's too loud), pause, and your words scrolling as you speak. Takes and clips (a file, or any of your audio) play top to bottom: drag ⠿ to reorder, set where each starts and ends, a gap after it and its volume; click a waveform to listen from there. **✨ Clean**: cut the silence at the ends, remove rumble, remove background noise (light or strong), noise gate, de-ess, even out loud and soft words, level the loudness (or ✨ Make it clean for all the usual ones). **🎭 Voice**: a **Voice** dropdown (Natural, Deeper, Higher, Narrator, Giant, Chipmunk, Radio, Telephone, Robot, Cave, Autotune, then your own voices with ★; see *Picking a voice* below), pitch, speed, bass, treble, echo, sounds like. Opened on its own, it also has a **📜 Lyrics** box (see *Lyrics* below). **🔊 Sound effects** at moments. **🎚 Finish**: fades and loudness. The round button at **Hear the result** plays it, then **Save to library** in Voice details, below. ↶ ↷ (⌘Z) undo inside the studio. It's all done on this Mac with ffmpeg (no model): light on memory.
- **Kept like the generated voices:** an uploaded or recorded voice is in Catalog → Audios as a voiceover, tagged “uploaded voice” or “user recording” (generated ones are now tagged “generated voice”), and when it's a scene's voice its words are timed by the project's word timing (Default settings → Captions → Word timing for subtitles).
- **Each take has its own settings** (second pass, same day): click a take (or its ✨ 🎭 button) and the Clean and Voice tabs below are that take's ("Settings for Take 2"); ⧉ Same for every take copies them to all. A new take starts with the picked take's. Sound effects and Finish are for the whole voice.
- **Edit any voice in the studio:** Library → Audios → ✎ Edit on any sound → **Edit the sound** → Open the voice studio, folded in its Details (2026-12-30; a voiceover made in the studio opens with its takes and settings; saved as a new voiceover, the original stays), and **Edit this voice** in a scene's Voice studio, on whatever voice it has, generated ones too (saved as the scene's voice; the one before goes to Recently deleted).
- **Effects on voice cards:** every voice card (the project's Default settings → Voice, and a video's Setup → Voice) has 🎛 Effects: the studio's Clean and Voice settings, put on every voice that card makes right after it's made. Agents can set them in scripts (`effects` on a card; a video document's own `voices`).
- **Errors:** every error box and alert has ⧉ Copy: the whole error (what it said, the request, the studio's answer, the page and time), to paste into a chat.
- **🎵 Autotune** (a take's Voice tab): Off, Soft (natural, glides) or Hard (snaps to each note), with the key and major/minor found from the take itself ("find it", the default: the result says which key it found), or a key and scale you pick, or Chromatic (every note). Each moment moves to the nearest allowed note, so the voice still goes up and down. Light: the pitch is found every 20 ms and moved with ffmpeg.
- **Subtitles and your own voice:** an uploaded or recorded voice's subtitles are the scene's narration, each word at the moment you say it (the project's word timing listens to the voice and follows your pauses). If the voice says other words, its Voice tab says so and shows what it heard: **Use what it says as the narration…** (correct it first), or change the narration and press **⟳ Time its words**. Changing the narration never makes a model remake your own voice. (Voices uploaded or recorded before 2 December had wrong subtitle timings from a bug: they were taken off at start; ⟳ Time its words fixes them.)
- **Where subtitles break** (2026-12-29): a group of subtitle words ends at the end of a sentence (the Hindi । too), then at a comma, semicolon, colon or dash, then where the speaker clearly pauses, and never just before a joining word like *and*. A group has at most 6 words (5 for karaoke), even without punctuation, and a word is left on its own only when it is a sentence. The words' timings don't change, and made scenes aren't marked out of date.
- **A small echo is kept** (2026-12-29): a voice echo with a short fade used to be rounded away to nothing; it now keeps its small value. Usual settings sound as before.
- **✂ Split a take in two:** click its waveform where it should be cut (an orange line), then ✂; without a line it's cut in the middle.
- **Opened again as it was:** a saved voice keeps its takes and settings, so the studio (Edit this voice, in a scene's Voice studio) shows them again to change.
- **Tuning a voice** (2026-12-08; cards since 2026-12-31): a take's **🎭 Voice** tab has a **Tuning** button that opens the tunings as cards, yours first, with a search and ▶ on each. The sliders under it fine-tune; moving one shows *Your own settings*. **＋ Save as new** keeps the take's Voice **and** Clean settings as a card under a name of yours. With one of yours chosen, **💾 Update it**, **✎ Rename** and **🗑 Delete** are there too, as in **Catalog → Audio → Voice tuning**. A voice card's 🎛 Effects has the same button. Choosing one copies its settings, so changing or deleting it later doesn't change takes or cards already set.
- **Lyrics** (2026-12-08): when the studio isn't opened from a scene (on its own with `start.sh`, or Catalog → Audios → 🎙 Voice studio), its **📜 Lyrics** box is yours to type or paste into: the words scroll while you record, and they're saved with the voice, each word timed (by the word-timing model when there is one, else spread over where you speak). Edit the sound → Open the voice studio opens the voice with them, and the studio's own page shows them under each voice.
- **Layers** (smart overlays are in it too since 2026-12-27): drag a row (⠿) up or down to reorder; the title text and the captions can be dragged on the screen too (or set Across and Down), as pictures can.

**Studio changes of 2026-12-02 (eight asked together):**
- **A video's own voices:** a video's Setup → Voice has voice cards too, as a project's Default settings → Voice does. Its scenes pick from the video's and the project's (Scene → Voice → Speaks with); a scene without a pick speaks with the video's ★ default, else the project's. The project's are listed under the video's.
- **Word timing (Whisper) in a project's Captions:** Default settings → Captions → *Word timing for subtitles* picks the word-timing model (Connections → Audio based → Captions; Whisper) that times each new voice, so the studio's own subtitles and the mouths follow the real words; *None* spreads the words evenly. (The caption site above it is something else: a site that captions the finished video.)
- **BG Elements:** Components → Elements is now called **BG Elements** (a project's page and a video's).
- **Custom template:** a scene that changed its template for itself shows *Custom template: <the template's name>* in Scene → Template. **Save as a template**, beside Save for this scene in the 🧩 Template editor (since 2026-12-30; it was a ＋ on the Scene tab), saves the scene's version as a template of its own (name, description, tags; its cast with each one's place from Layers, sounds, background elements and motion on top), and can make it this scene's template (its own changes cleared) and one of the video's templates. ↶ takes it back.
- **SFX is in Audio:** in the template editor (a template's page and a scene's template pop-up) SFX is a tab of **Audio** (it was Sound), not a part of its own.
- **Text and captions in Layers:** 📐 Layers lists the title text and the captions with the pictures: ↑ ↓ (or To front / To back) puts them in front of or behind any picture, 👁 hides them in a scene. Put behind a picture, they're drawn with the pictures, so they move with the camera.
- **Atmosphere (it was Motion on top) is the template's:** a scene's BG tab no longer has the motion buttons: it's in the template editor → Backdrop → *Atmosphere* (a template's scenes all get it). The BG tab (a template scene: its ✎ pop-up → Backdrop → Background, since 2026-12-08) shows what a scene has, and ✎ Change opens its template pop-up there to change it for that scene only (None works too).
- **Custom layout:** Layouts has *Custom: as the cast*: as many characters as the cast has, each where you put it (Cast, Layers), none turned round by itself.

**Voice volume and loudness** (Default settings → Voice, and a video's Setup → Voice; 2026-12-02): how loud the scenes' voices are in the finished video (100 % as made, up to 300 %), and whether the finished sound is levelled to about -16 LUFS, as most reels are. Sound effects and music keep their own volumes; a limiter stops the loudest moments from clipping. Changing either means building the video again.

**Equaliser** (Default settings → Voice, and a video's Setup → Voice; 2026-12-18, voice studio add-on): the whole finished sound (voices, music, sound effects) through one of the voice studio's equalisers, after the mix and before it's levelled: Off (the default), Voice clarity, Warm narrator, Podcast, Remove mud, Under a voice, Bass boost, Brighten, Remove hum, or one of your own (made in Voice studio → 🎚 Equaliser). Changing it means building the video again. Without the voice studio add-on the row is a button that says to contact the app administrator; an equaliser chosen earlier is kept but not applied (the build's Sound and finishing step says so). A video finished in the film editor's post production keeps its equaliser too (2026-12-18; before, the film editor's export levelled the sound but left the equaliser out).

**Auto-ducking** (Default settings → Voice, and a video's Setup → Voice; 2026-12-18, voice studio add-on): Off (the default) or On. On, the music drops by itself while a voice speaks and comes back up in the pauses (a sidechain compressor keyed by the voices; sound effects are left alone). It works through the same hook as the equaliser, so without the voice studio add-on the row is a button that says to contact the app administrator, and a choice made earlier is kept but not applied (the build's Sound and finishing step says so). Changing it means building the video again. In the film editor's post production, a video laid out there for the first time gets its Music track's **Duck under voices** switched on to match.

**A project's voices** (Default settings → Voice, 2026-11-30): besides the project's language, voice and voice model, **Voices of this project** keeps named voices as cards (**＋ A voice**): each has a name (Narrator, Kid, Guruji…), its **model** (any voice model in Connections, or the project's), its **voice** (a menu of that model's own voices: the card's model, else the project's, else the first voice model; changing the model clears a voice it doesn't have), how it's **made** (plain or expressive), its **speed**, its **language** and a note on who it is (agents read it). **★** marks the default: scenes without a pick speak with it. **Save voices** keeps them. In a scene's **Voice** tab, **Speaks with** picks one, or **Same as the scene before** (follows back, so a run of scenes keeps one voice and changes together); the **?** explains it. After changing it, make the voice again.

**Default settings** sets what each new video starts with; every video (and clip) can still change its own on its page. Its sections: **Cuts**, **Sound**, **Captions**, **Voice** (language, voice, voice made and voice model), **Style** (subtitles, template, camera, how scenes are made, **Baseline audio**: the music card its videos' scenes play when they have none of their own, and **Templates this project uses**: the chosen ones, each with ✕ to take it off, and **＋ Add templates**, a pop-up with a tick for each template and a search) and **Thumbnails**.

**Changing a project changes its new videos only.** The videos it already has keep the settings they were made with (shape, crop, watermark, formats, cuts, sound, captions, voice & style, templates, prompt words, the thumbnail template and the posting texts), and the studio says how many kept theirs. To change one of them, change it on that video's page. (What isn't kept: the project's name, folder, picture, common images and the accounts its videos may post to.)

The defaults:
- **Cuts**: the parts cut out of every new clip when its video arrives (several allowed, from the start or before the end). They start as the site's timed marks in Connections (**↺** goes back to them).
- **Sound**: 🎬 **the clips' own sound only**, 🎵 **music instead** (new clips start with 🔇 on), or 🎶 **music over the clips' sound**. Tick tracks from **Catalog → Audios**: they're **given out in turn** to new videos (round robin: 1st video the 1st track, 2nd the 2nd, …), with a volume, fades and 🔁 loop. Or choose an audio site to **make one for each video** (a link on each video's Sound). A video follows the project's sound until you change its own.
- **Captions**: the caption site already chosen on each video's **Captions**.
- **Thumbnails**: the project's **template** with each video's title, **pictures from Catalog → Images given out in turn**, or none (YouTube picks).
- **Crop & watermark** come from the project too, as before. A **new project's crop starts by cutting away its site's watermark areas** from Connections; **⌖ Site's marks** in any crop box does that again.

Explanations sit behind **?** buttons: point at one to read it, click it to keep it open. All folding sections start closed, and close again when you change page or reload; groups in the left menu stay as you left them until a reload, so the menu doesn't fold away under your click.

**Collapsible sections look different by what they are:** page sections are cards with a blue arrow; settings groups (project settings, defaults) are panels with a blue stripe; folders (watermark folders, inbox groups) are folder tabs; small extras (the copied prompt, more details) are dotted links with ＋ / −; guide chapters are numbered.

**New project** asks first what the project does (**Video generation** or **Video clipping**; point at one to read about it) and its site (icons; point at one for its plan, notes and limit), then only its **basics** (name, topic, folder, description, picture). It starts vertical; the shape, prompt words, crop, watermarks and publishing are set afterwards in **Edit project**.

**A whole new project from JSON:** the **New project** pop-up has tabs along its top: **Set it up** (the form above) and **Import from JSON**, which opens its own tabs: **Paste JSON**, **JSON file** and **Format** (every field of a project, and of each video in it, with what it does; **Copy the format** and **Copy an example**, to give an AI agent). One document holds the project's settings (`project`: its name and site, which are needed, and anything New project and Edit project set: shape, style words, voice, subtitles, templates, captions, thumbnails, YouTube settings, accounts…; also its **voices** (named voices, which its scenes pick by name in `voice_pick`), its **creation style** (`styles`: a style of yours per header by its title, or `{title, text}` for a new one, added to your Creation style) and its own **instructions**), its common **images** (characters, places and things with their pictures from your images) and its **videos**, each in the video format (title, script, setup, images, every scene; `stage: "script"` to park one). Press **Check**: nothing is made yet. It says what it will make (the project, how many images, videos and scenes) and lists every problem with its fix, as a video's import does: a site or template with a misspelt name (the nearest is offered), a picture not in your images, a setting out of range (left out), a part it doesn't know. Then **Import** makes the project, its images and each video with its scenes, and opens the project. The format: `/project-format.json`.

### Lists as cards, and ＋ for new things

**Videos in this project** (under **Description**, the tab a project opens on; it had its own tab until 2026-12-29) shows each video as a card (a frame of it, its clips and where it's posted), with the same filters as All generations, a search box and a sort menu.

![A project's videos as cards, with filters, search and sort](../../static/graphics/guide/project-videos.jpg)

**AI Scripts** shows each script as a card, with its projects in a menu on the left (press one to see only its scripts) (filter: with clip ideas, with notes, no project, can't be read; search; sort): click one to open it in a pop-up. The **Idea Board** is laid out the same way: ideas as cards, their projects in the menu on the left (pinned first), with filters (pinned, with pictures, made into videos, not used yet), search and sort; click one to open it, ☆ pins it, and its **⋮** menu has Open, Make a video and Delete. **All generations** has a search box too.

**Making something new is a ＋ button**, not a box on the page: a new video (beside Edit project), a new idea (Idea Board), asking an agent for scripts (AI Scripts), a caption or hashtag set, a watermark. Each opens a pop-up (the watermark, its page).

![Making a new video: ＋ beside Edit project, then its title and clip ideas](../../static/graphics/guide/new-video.mp4)

Hover labels and **?** explanations show over pop-ups too. Every pop-up has **×** at the top right. Closing one that has changes not saved yet (×, Esc or Cancel) asks first: **Save**, **Don't save** or **Keep editing**. Folding a section with changes not saved (a project's crop or defaults, say) asks the same.

**Resources** in the left menu holds **Concepts** (AI Scripts and the Idea Board), the **Connections**, **Branding** (Hashtags, Captions and Watermarks) and the **Catalog** (templates and their blocks). AI Scripts groups scripts by the project they're for. Every project picker (Idea Board, inbox, All generations) lists projects outside folders first, then one folding group per folder.

Icon buttons (⇤ ⇥ start/end here, 📋 copy the time, ✂ crop & watermark, ↺ reset, ⬇ export, 📂 show in Finder, 📎 add a file, 🗑 delete, 🔁 loop) show their name when you point at them.

**📎 (add a file)** on a clip takes that clip's video from a file on your Mac. Use it when a download wasn't picked up by itself (it came from another address, or you saved it somewhere else), when you made or edited the clip in another app, or for footage you filmed yourself.

## Editing before the clips are joined

A clip's **Trim, speed & sound** opens under the player with **⏱**:

- **✂ Cut a part** takes parts out. The first press cuts every time the site's watermark shows that isn't cut yet (the project's **Defaults → Cuts**); after that, each press adds one second from where the clip's player is. Set its from/to; × keeps it again. Several cuts are allowed.
- **Names:** every clip has a name of its own from when it's made ("Clip 4": the next free number), and **moving clips never renames them** (2026-12-08; before, an unnamed clip was labelled by its place, so reordering changed its label). Double-click a clip's name to rename it; Enter keeps it, Esc doesn't, empty gives it a "Clip <n>" name again. Clips made before 2026-12-08 without a name kept the label they showed then.
- **Time precision:** ⚙ ▾ → **Site Settings** → **Time precision** sets how exact times are, everywhere they're shown, typed or copied (📋): 0.1, 0.01 (the default) or 0.001 s.
- **Start / End**: where the clip starts and ends, in seconds. End starts as the clip's full length, which is read when the video arrives and saved with the clip (older clips get theirs read the next time they're opened). **⇤ / ⇥** take the time from the player, and **📋** shows the player's time as it plays and copies it to the millisecond (0.001 s), to paste into Start or End.
- **Speed** 0.5× to 2×, **🔊/🔇** mutes its sound, and **🎬/🚫** leaves it out (it stays in the list but isn't joined). These are toggles: lit up when on.
- Drag a clip's card on the scene board to change the order.

Nothing is cut or copied: it's all applied when you press **Build** (and to exported clips). Undo works for every change. New clips from a site with a start or end mark (Connections) come already trimmed by that much.

## Scheduling posts

In the dashboards, **⏰ Schedule…** next to Upload picks a day and time.
- **Instagram:** its API can't schedule, so Pixel Studios uploads it at that time. Keep the studio running (and the Mac awake). If the studio wasn't running then, nothing is posted later by surprise: once it's more than 15 minutes late it's marked **missed**, and you upload it or schedule it again.
- **YouTube:** choose either the same (Pixel Studios uploads it then), or **Upload now as private; YouTube makes it public then**, which works even with the Mac off.
- A scheduled video shows **scheduled** with its time and a **Cancel** link. Build it before the time, or it won't go out. **Upload** is refused while the studio is to post it at a set time (it would go out twice): cancel the schedule first.
- If **Upload now as private; YouTube makes it public then** fails, its time is cleared and the error says so: upload it again to post it now, or schedule it again.
- **Refresh stats** on Instagram: a post deleted there shows *not found on Instagram (deleted?)* under its video; the others' numbers still come in.
- Scheduling needs the **publishing add-on** (see **Add-ons**). A post scheduled earlier that comes due without it (or without that platform's folder) isn't dropped quietly: it's marked **failed** with *Publishing cannot connect. Ask the administrator.*, an alert says so, and the video's **Publish** tab shows it.

## YouTube thumbnails

**One setting decides (2026-12-01):** what a video without a thumbnail of its own gets is set in one place, the project's **Branding → Thumbnails** (a box under the branding box since 2026-12-21; it was in Default settings before) (the project's template with the title, pictures given in turn, or none). Edit project's YouTube section keeps the template picture and says which mode is on, with **Change it**. (The old "Use it for every video…" box is gone; projects that had it off on the template read as "none".)


Under the finished video, **YouTube thumbnail** sets the picture YouTube shows (preparing it needs no add-on; sending it is the YouTube publishing folder's):
- **🖼 From your images…**: opens your pictures in a pop-up (search and tag filter) to pick one from **Catalog → Images** (upload your own there, or make one on an image site, download it and add it). **Make one on an image site ↗** goes there.
- **Keep in Images** saves the thumbnail you made (a frame, the template with the title) in Catalog → Images, to use again.
- **A frame of the video**: slide to the moment (with the video loaded, it follows) and **Use this frame**.
- **Upload a picture…** of your own.
- **Use the project's template**: in **Edit project → YouTube → Thumbnail template**, choose one picture for the whole project, the title's colour and place (top, middle or bottom). Each video's **title is written over it**. With **Use it for every video…** ticked, videos without their own thumbnail get one made from it when they're uploaded.

It's sent right after the video. YouTube takes custom thumbnails only from **verified** channels (YouTube Studio → Settings → Channel → Feature eligibility), and Shorts mostly ignore them. If YouTube refuses, the video is still posted and the dashboard says why.

## Scene voices, plain or expressive

A scene the studio makes can have its **voice made on this Mac** by any voice model in **Connections → Audio → Locally hosted** (goonj, Kokoro, or one you add later). On a video's clip, open **🎙 Voice** and press **🎙 Make the voice** (**Make it again** replaces it; the old one moves to Recently deleted). The voice goes into **Catalog → Audios** under **Scene voices**, in a folder for its video. At **Build**, each scene's voice is mixed into the finished video by itself, from its scene's start to its end, in the scenes' current order (music stays as it is; a voice you also added by hand as a sound isn't added twice). Making the voice also sets the scene's **Length** to the voice plus 0.8 s, unless you set a length yourself. If you also have a word-timing model (whisper.cpp), the voice's words are timed too (the words shown are always your narration as written; whisper only says when each is spoken), so a talking character's mouth follows them and the scene lasts as long as the voice.

How it's spoken is set in the project's **Voice & style** (or a video's **Setup → 🎙 Voice**):
- **Voice made → Expressive** (**new projects start with it**, since 2026-11-28; projects made before keep what they had). Then:
  - **Line by line:** the narration is spoken one line at a time (each line break and each sentence), or the scene's own **Lines**.
  - **Dialogue delivery:** each line is said in one of the ways in the Catalog (happy, whisper, mysterious, or your own), with an **intensity** (0 to 1, how strongly). Its **speed** is sent to the voice model; its **pitch**, **volume** and **reverb** are put on afterwards by the studio.
  - **Pauses:** each delivery has a pause after its line, a line or scene can set its own **pause after**, and you can write `[pause 0.6]` anywhere in the words for a 0.6 s pause.
  - **Joining:** the lines are joined into one voice, and the words are timed as above.
- **Voice made → Plain** (what older projects use, and what an empty setting means): the narration is read in one go.
- **Voice model:** which model speaks (empty = the first voice model in Connections).

**Generate, step by step** (2026-12-30; when the voice is Expressive):
1. **Who speaks**: one of the video's or project's voices.
2. **What is said**: the scene's lines, each with its own **Dialogue delivery** button, **Strength** and **Pause after**. With no lines of its own a scene says its narration, a line per sentence. **＋ Line** adds one, ✕ takes one off, and **Use the narration again** drops them all. **Edit as text** has them as text: `(excited 0.8) Banana थोड़ा सा radioactive होता है! [pause 0.6]` then `(calm) लेकिन डरने की कोई बात नहीं।`.
3. **How it is said**: the delivery for lines that have none of their own, with its **Delivery settings** (below). When every line has its own, **Say them all one way…** gives them one.
4. **Silence at the end of the scene**: seconds after its last line.

Then **Make the voice**, at the end.

**Delivery settings (2026-12-30):** under the delivery you picked, in the Voice studio, are its settings: how it is said, speed, pitch, volume, echo and the pause after. Change them and they hold for this scene only; the card in the Catalog and your other scenes stay as they are. ▶ speaks a line with them, and **Back to the card's settings** takes them away. When the scene's lines are said in different ways, there's a button for each. Make the voice again to hear them in the scene.

**Dialogue delivery** (2026-12-29; it replaces the emotion table): **Catalog → Audio → Dialogue delivery** has a card for each way of saying a line: its name, a description of how it is said, and its sound in plain words. Press a card to hear it in the **play area**: write the line it says, change its settings and hear them, then **Save to this card**, or **Save as my own card** for a built-in one. **＋ Create** makes a new one; ⋮ has Edit, Duplicate, Tags and Delete; Filters, Sort and Contents work as on the other Catalog pages.
- **The description** is for voice models that take written directions, such as Qwen3-TTS: it is sent with the line, unless the line or scene has its own **How to say it**. Say the feeling first, then pitch, pace and loudness in concrete words (low, slow, soft), in two or three short sentences. Leave out age and gender: the voice card says those. **Sound** (speed, pitch, volume, echo) is what the studio does to the voice of the other models. The pause after a line is used for all of them.
- **Emotion recording (2027-01-01):** with IndexTTS as the voice, each line (and the scene, **Whose emotion**) can borrow its emotion from a recording: press **Emotion recording** and choose an actor saved from CREMA-D, or any sound in the Library. The voice stays the voice card's. Left empty, Qwen3-TTS voice design acts the line first, from **How to say it** or the delivery, and that is borrowed. **Strength** is how much.
- **Singing (2026-12-30):** **singing ballad** and **singing theatre** ask for a stage song. Only a voice model that takes written directions sings them, as a sung kind of speech with no set tune; any other model just reads the line. Make a few takes and keep the best.
- **Picking** takes any of them straight from the Catalog, as template cards are picked. A project or video that has its own version of one (set by Auto-pilot or an import, or kept from the old emotion table) has it marked in the picker; **↺** there goes back to the Catalog's. For another version of your own, press ⧉ on a card in the Catalog.
- One that a scene, video or project uses can't be renamed or deleted. If a scene names one that isn't there, its words are spoken as neutral, and the scene's Alerts say so.

**Voices that act** (since 2026-12-30): with a voice model that acts (Qwen3-TTS for English, Indic-Mio for Indian languages; set up in Connections → Audio, see guide 08 of the locally hosted models add-on), the scene and each line get a **How to say it** box (up to 300 characters, like `a frightened whisper` or `an old woman, tired`). The model acts the emotions it can, so the studio adds no speed, pitch or reverb of its own for them. The voice card gets **Description** (the voice in words) or **Voice sample** (one from **Catalog → Audio → Voice samples**, or a recording in your Library that is your own voice or used with permission), and a **Seed** so every line sounds like the same voice. Changing these marks the scenes that use the card for remake; older projects are not marked. Other voice models sound exactly as before.

## Sound: music and voiceovers

**Catalog → Audios** keeps your **music and voiceovers** (**Add audio files…**: MP3, M4A, WAV, AAC, OGG or FLAC, in `user-data/media/audio/`), each with a name and a note for its licence (the small buttons at the bottom of a sound's card open it in the voice studio, change what it was made from, or edit its details; hold the pointer over one to see which), and lists sites to find or make them (free music libraries, AI music, AI voices), with what their free plans allow. A track only plays when you press play.

On a video's page, **Final video → Sound** mixes them in when it's built:
- **The clips' own sound**: 0% (silent) to 200%.
- **+ Add a sound** (up to 8, for music, voiceovers and effects) opens your audio in a pop-up as cards (▶ to listen first, filter music, voiceovers or effects). Each sound is then a card: **▶** plays it, **Change** picks another, × removes it, and below are its **volume**, **plays from … to …** (seconds into the video; empty to = until the end), its **fade in** and **fade out**, **from** where in the track, and **Loop** (for music shorter than the video).
- The sound fades out over the last second. **Save**, then **Build**.

**Licences matter:** free AI music (Suno's free plan, ElevenLabs' free plan) is non-commercial; YouTube Audio Library music is safest for Shorts; Pixabay tracks can draw a Content ID claim you dispute with its licence. The notes on each site say which.

## Checking the finished video

**Check the video** (a project's Default settings → Style, and a video's Setup → Checks, 2026-12-14) is **Off** at first. Set it to **On: check it after each Compile** and, every time the video is compiled, the studio watches and listens to the finished video on this Mac with ffmpeg (no model, no internet) and lists what it finds in the video editor's **⚠ Alerts about this video**, under the scene where it happens:

- **Loudness:** the whole video is much quieter or louder than reels usually are, or its loudest moment clips.
- **Voice and music:** in a scene, the music is nearly as loud as the voice (less than 8 dB under it), so the words are hard to follow.
- **Dead air:** a second or more where nothing at all is heard (the last second, which fades out, doesn't count).
- **Black picture** and **Picture not moving:** black for over half a second, or nothing moving for 4 seconds.
- **Cut off by the frame** (2026-12-24): a character's head, hand or the thing they hold is outside the picture at some moment, with the camera's zoom counted. Someone walking in or out isn't listed.
- **Words cut off**, **Words too small** and **Caption over a face:** the title text or the captions go past the edge of the frame, are smaller than about 2.5 % of its height, or cover a character's face. These come from the scene as drawn, so they show before Compile too.

Each warning says what to change. The list is only in the Alerts window: nothing is changed for you, and the video is compiled as before. **Check the compiled video** at the bottom of the Alerts window runs the checks now, whatever the setting (for a video compiled before you turned them on). After a new Compile the old findings go; a video changed since it was compiled says its findings may be out of date.

## Video styles (2026-12-27, the Video styles add-on)

A video style is a whole look laid over any template: colours, grain, paper edges, shadows, and movement in steps of 10
or 15 pictures a second, as in hand-made films. Captions and talking mouths stay smooth. It starts at **None**.

**How to: give a template or a scene a style**
1. Open the template editor: a template's own page (Catalog → Templates, then the template) for all the scenes that
   use it, or a scene's template editor (the box under the scene) for that scene only.
2. In its **Blocks** side menu press **Camera**, then **Video style** in Camera's own menu.
3. Pick a style (Silent Film, Paper Cutout Puppet, Pixel Art, Whiteboard Explainer…). Its few controls show under it (hover each for what it does), and
   the preview beside them moves as you change them. **Back to the style's own settings** clears your changes.
4. Press **Save**. In a scene, the first entry (**Same as the template**) follows the template; **None** turns the
   style off for that scene.

(Owner, 2026-12-27: the style is picked in the template editor, not in Setup → Visuals.) A scene follows its own style,
then its template's, then a style its video or project kept from before. **Variation** gives the same
grain and wobble every time for the same number, so the preview and the made video match.

**Styles for 3D scenes** (2026-12-28, shown only when the 3D player add-on is installed): **Low Poly Neon 3D** (flat
faces, dark colours, glowing neon edges and floor lines, a dark sky) and **Papercraft** (folded paper or card, soft
colours, darker cut edges, a paper sky, 15 pictures a second), **Cardboard Diorama** (a cardboard world in a box,
one lamp over it), **HD Pixel Sprite 3D** (big square pixels with a few shades, outlines) and **Hand Puppet Theater**
(felt, the characters bob like puppets, a stage lamp and curtains). Their card says **For 3D scenes**: they change only a
scene whose picture behind is a 3D scene made in the 3D scene maker, and leave any other scene exactly as it is (the
settings say so when you pick one there). A land or thing that has its own **Surface** keeps it under Papercraft, Cardboard Diorama and Hand Puppet Theater.
Without the 3D player a saved one is kept, not applied. **None** brings the 3D scene's own look back.
