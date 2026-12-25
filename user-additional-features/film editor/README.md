# 🎞 Film editor (an add-on of Pixel Studios)

A video editor with a timeline, for **post production** (2026-12-08, asked by the owner). It looks like most editors: the
preview in the middle, the video's settings on the left, the selected piece's settings on the right, and the tracks
along the bottom, with video tracks above sound tracks. Everything is exported with ffmpeg on this Mac: no AI model,
no paid service, no outside library.

## In Pixel Studios: a video's post production

Open a video, click its **🎬 Final video** card, then **🎞 Post production**. The editor opens with the video laid out the
way Compile joins it:

- **Video:** each scene as its own piece (cropped, watermarked and trimmed as Compile makes it, with its own sound).
  **Overlay** is the video track above it (higher tracks are drawn on top, as in other editors), for pictures, stills
  and clips over the scenes.
- **Voices**, **Sound effects** and **Music:** each scene's voice, each sound effect and the music, where Compile mixes
  them in. **Every voice is there** (2026-12-08): a scene's own voice and each of its **voice pieces** (Voice tab →
  More voice pieces), each a piece of its own; one that starts while another voice plays goes on a voice track of its
  own (**Voices 2**…). A voice added to the video after you edited it is put in once, next to its scene, with a note.
  **＋ Add → 🎙 Voices** lists them all; one marked ⚠ starts outside its scene (after its end, because the voice
  before it is longer than the scene, or in a trimmed-off part), so Compile leaves it out and the editor doesn't put
  it in: drag it where you want it, or make the scene longer.

What you can do:

- **Never two pieces at once on one track** (2026-12-08): trims stop at the next piece, and pasting, duplicating,
  ⌥-nudging and typing a start or a track keep to the gaps (the nearest one that fits). A drop where another piece is
  makes room (below); with a locked track in the way it goes into the nearest gap (within 2 s, or its own length, of
  where you let go; else back where it was).
- **Dropping onto a taken spot makes room** (2026-12-08, owner): drag a piece (or drop one from ＋ Add) onto another
  piece and the pieces make room instead of the drop going to a gap: on the first half of a piece it goes in before
  it, on the second half after it, and everything from there on that track moves later by just enough. Pieces linked
  to the ones that move go with them, and on ⛓ sync-locked tracks the same room is made from the same time, so voices
  stay with their scenes. The video gets longer (a note says how long it is now); ⌘Z puts it all back. With a locked
  track in the way, the drop goes to the nearest gap as before.
  An older edit that had overlaps is sorted out when it opens: the later piece moves to the nearest free track of its
  kind (above for video, below for sound; a voice only onto a voice track, and never onto a ducked track unless it
  was on one), or to a new track (at most 24).
- **Place, size, crop and shape it on the frame** (2026-12-08, video tracks): select a picture or clip and pause; drag
  it on the preview to move it (it snaps to the frame's edges and middle), drag a corner or edge to size it (⇧ on a
  corner keeps its shape). **✂ Crop** (on the left, under On the screen) switches the handles to cutting its sides off. Its settings
  have Left / Top / Width / Height %, Crop %, a **Shape** (rectangle, rounded with a Corners slider, circle / oval,
  heart, star, diamond) and quick places (⤢ Whole frame, ▣ In a corner, ◎ Middle half size, ↺ None). The export draws
  it the same way.
- **Trim** a piece by dragging its left or right edge. **Move** it by dragging it, along the timeline or onto another
  track it fits on. **Split** it at the playhead (S or ⌘B; linked pieces split together). **Delete** it (Delete), or delete it and close the gap
  (⇧Delete). **Duplicate** it (⌘D), **copy and paste** it (⌘C, ⌘V), and ⌥-drag to move a copy (the original stays).
- **A voice can run into the next scene:** voices are pieces of their own, so drag one past a scene's cut, or trim its
  end longer.
- **🔊 Detach sound** (right-click a scene, or in its settings) puts a scene's own sound on a sound track, linked to its
  picture. Trim or move the sound on its own to let it start before the cut or carry on after it (J and L cuts).
- **Fades:** drag the small dots at a piece's top corners, or type them in its settings. **Volume** (0–200 %),
  **speed** (0.25× to 4×), **loop** for a sound, and **fit or fill** for a picture are in its settings.
- **❄ Freeze frame:** a still of the frame under the playhead, 2 s long, on the nearest track above that's free
  there (a new video track on top when none is).
- **Link** pieces so they move together (select several with ⇧-click, then 🔗 Link them), and unlink them again.
- **Tracks:** rename one; 👁 hide a video track (it isn't drawn or heard, in the export too); 🔇 mute a track; 🔒 lock
  one so nothing on it changes by mistake. **⤵ Duck** makes a sound track (music) go quieter while voices and other
  sounds play. **＋ Video** and **＋ Sound** add tracks. More (2026-12-08, the owner's picks):
  - **🎧 Solo:** hear only the soloed tracks while you play here (only for listening: not saved, not exported).
  - **⋯** (or right-click a track, its name or an empty part of it) opens its menu: a **volume** for the whole track (0–200 %, on top of each
    piece's), **opacity** for a whole video track, a **colour** label (its pieces get a stripe), **height** (small,
    normal, big; ⇧-click sets every track), the same switches as its buttons, **select all on the track**, **select
    everything after the playhead** (on this track or on all), **⛓ sync lock**, **▲ ▼ move the track**, **⧉ duplicate
    it** with its pieces, and **🗑 delete it** with its pieces (asks first; ⌘Z brings them back).
  - **Move a track** by dragging its ⠿ up or down (video tracks stay above sound tracks).
  - **⛓ Sync lock:** when you close a gap (⇧Delete) on a sync-locked track, every other sync-locked track closes the
    same time too, so voices stay in line with their scenes. Delete a scene and its voice together and both tracks
    close the same gap; a track that keeps a piece inside that time stays as it is, and the editor says so.
- **＋ Add** (2026-12-24, in the top bar) opens a pop-up with the scenes, the voices, 📁 files brought in from your Mac, and
  your Catalog's sounds, pictures and videos: press ＋ on one to add it at the playhead, or drag it onto a track (the
  pop-up steps aside while you drag). It stays open until you click away or press Esc.
- **The top bar's buttons are symbols** (2026-12-24): rest the pointer on one to see what it does. How far an export or
  a save has got is written beside **Film editor**.
- **Two sides** (2026-12-24): the left has the whole video's settings (fade at the end, loudness, which Final video is
  used) and **On the screen**, how the selected piece sits on the frame; the right has the selected piece's own settings.
- **Right-click menus are short** (2026-12-24): a piece's has a row of symbols (split, copy, paste, duplicate, delete,
  delete and close the gap), then **Speed ▸**, **Fades ▸**, detach its sound, freeze frame and link. Speed and fades
  go on every selected piece. A track's has its sliders and switches, then **Select ▸**, **Colour ▸** and **Height ▸**.
- **Snap** (N) makes pieces stick to the playhead and to other pieces' edges; hold ⌘ while dragging to move freely.
- **Undo and redo** (⌘Z, ⇧⌘Z) undo every change. It saves as you go.
- **Keys:** Space or K plays or pauses, ← → step a frame (⇧ a second), ↑ ↓ jump to the previous or next cut, + and − zoom,
  ⌘ + scroll zooms where the pointer is, ⇧Z fits the whole video. All of them: Site Settings → Shortcuts → Film editor.

**Save** (2026-12-08) makes the edit into a video of its own, kept as a **version** under a name you give (blank:
"Version N"). The Final video doesn't change. The versions are on the video's timeline, on the **🎞 Post production
video** card after the Final video card, newest first: pick one to watch it, ↗ open it, 📂 show it in Finder, or 🗑
delete it (it goes to Recently deleted, and comes back from there). They're kept in `post-production-saves/` in the
video's folder.

**Export** makes the edited video the video's **Final video**, the one that's posted. The compiled one is kept:
**↩ Use the compiled one** (in the editor, or on the Final video card) switches back, and **Use the edited one**
switches again. Only the project's main shape is edited; any other shapes (the project's crop versions) stay as
Compile made them, and say so on the Final video card and when you export one.

A **captioned version** remembers which Final video it was made from: switching between the compiled and the edited
one puts it out of date, and switching back makes it current again. The caption site gets whichever is the Final video.

**Your edits are a separate edit list:** the scenes themselves never change. It's kept as `post-production.json` in the
video's folder, and its export as `post-production.mp4`. If you change a scene later, its piece keeps its place and
trims wherever they still fit (it's marked ⚠). A scene that's gone from the video is marked ⛔ and left out.
**Compile** again and the newly compiled video becomes the Final video; the edit is kept, marked out of date, until
you export it again. A scene added to the video after you edited it (a new or duplicated scene) isn't put in by
itself: the editor says so once, and you add it from ＋ Add → 🎬 Scenes. **Start over** forgets the edits and lays the video
out again as Compile joins it.

**Copies and moves:** files you bring in for a video and its stills (`user-data/film-editor/video-<id>/`) go into
Recently deleted with the video and come back with it, and go into a project backup with it (brought back only where
this add-on is installed). A video's JSON export (Import / Export) describes how the video is made, so it doesn't carry
the edit; nor does duplicating a scene.

A video without post production is built and posted exactly as before.

## On its own

```bash
./start.sh
```

(Short steps: `user-standalone-launch-instructions.md`.) It runs Pixel Studios on a private data folder (this folder's
own `user-data/`) and opens just the film editor's page at <http://127.0.0.1:8790/addon/film-editor?alone=1>. There you
make **projects** of any videos, sounds and pictures from your Mac (＋ New project: vertical 9:16, landscape 16:9,
square or portrait 4:5), edit them the same way, and **⬇ Export** an mp4 into the project's `exports/` folder (shown
in Finder). The same projects page is at `/addon/film-editor` in the full studio too.

## Without this folder

The **🎞 Post production** button (and the switch between the compiled and the edited one) shows a pop-up saying
"Contact the app administrator to get it", and so does `/addon/film-editor`. A video already using its edited version
keeps it as its Final video. Everything else works as before.

## Its files

- `addon.json`: what the studio reads.
- `server/` (see `server/README.md`): its routes (`/api/film-editor/…`), getting scenes ready,
  checking an edit list, and the ffmpeg export. Built with the studio.
- `page/*.js` (see `page/README.md`), `page/film-editor.css`: the editor itself.
- `start.sh`: the editor on its own.
- `user-data/`: its own data when it runs on its own (projects in `user-data/film-editor/`).
