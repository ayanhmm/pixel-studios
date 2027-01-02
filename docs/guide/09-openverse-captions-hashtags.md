# Openverse, captions and hashtags

## Openverse: free music and sounds

**Your audio** (in Catalog → Audios) shows each file as a card (scene voices made for videos too, tagged *scene voice*), **← All folders** to go back): **▶** plays it (one at a time: its file is loaded only when you press ▶, and let go again when it ends or another one starts), with its kind, length and licence; the bar filters (music, sound effects, voiceovers, from Openverse, needing a credit), searches and sorts; **＋** adds files; **⋮** renames it, changes its kind or note, copies its credit, opens its source, or deletes it.

**Catalog → Audios → ＋ Add audio → Online libraries → Openverse** is WordPress's free search of over 800,000 openly licensed audio files (music, sound effects, ambience). No account, and no limit in the studio (Openverse itself allows a limited number of searches an hour). Openverse is also a card in Catalog → Audios. Under **More filters**: where it comes from (Jamendo for music, Freesound for sound effects, or Wikimedia), sources to leave out, the file type, and only licences that allow commercial use and changes. Results show their genres and tags; **more like this** finds similar ones.

- Type what you want (for example *temple bells*, *calm flute*, *whoosh*), choose **Music** or **Sound effects** and a length, and press **Search**. **▶** plays a result (streamed from its source only when you press it).
- **Save** puts it in your audio with its **licence**, **creator**, **source** link and **credit line** kept beside it. Saving the same file twice doesn't make a copy.
- **Licences:** by default only **CC0**, **Public Domain** and **CC BY** are shown: they allow monetised videos and changes (trimming, looping, lowering it under a voice). CC BY needs a credit: **📋 Copy credit** on the file, then paste it into the caption or description. Turn on **All licences** to also see ones with limits (non-commercial, no changes, share-alike): they're marked ⚠, and saving one asks first.
- Openverse asks you to double-check each licence on the source page (**source ↗**). Some openly licensed tracks are wrongly registered in YouTube's Content ID, so for monetised videos CC0 is safest.
- The search goes from the studio to Openverse's address in `open apis/user-accessible-apis/openverse api/resources/configs/addresses.json` (`openverseApi`); the page never talks to Openverse.

## CREMA-D: actors' emotions

**Catalog → Audios → ＋ Add audio → Online libraries → CREMA-D** finds short recordings of real actors by emotion. It doesn't make a voice: a recording shows a voice model that takes one (IndexTTS) how a line should feel: choose it as a line's **Emotion recording** in Clip voice.

1. Pick the **emotion** (angry, sad, afraid, happy, disgusted, calm), and if you like women or men, how clear it should be, and words they say. Press **Search**.
2. **▶** plays a recording. The clearest come first: *95% clear* is how strongly listeners heard that emotion, not how good the acting is.
3. **Save** puts it in your audio, named, described and tagged (*emotion recording*, the emotion, *woman* or *man*), with its licence and credit line.

- The first search after a quiet time can take half a minute: the free service sleeps. If it says it is waking up, search again.
- Don't use a recording as a **voice sample**. The licence covers the recordings, but nothing found says the actors agreed to have their voices copied.
- Credit is asked for: **Copy credit** gives the line for your description.

## Captions: a captioned version

**Connections → Captions** lists sites that add animated captions to a finished video (CapCut, VEED, Kapwing, Captions, Zubtitle, …), with their free-plan limits and watermarks. On a video's page, **Final video → Captions**:
1. Pick a site and press **Export & open the site**: a copy of the finished video is saved (and shown in Finder) and the site opens.
2. Upload the copy there, add captions, and download the result. It's **picked up by itself** (the download is matched to the caption site, like clips are), or use **or add the captioned file yourself…**.
3. The captioned version is then **the one posted** (turn off **Post the captioned version** to post the plain one). If you rebuild the video, the captioned version is out of date and isn't posted until you caption the new build.


### No captions

A video's **Captions** tab has a **Captions** menu: **Same as the project**, **No captions** (the plain video is posted, even if a captioned version was made) or **Caption it on a site**. A project's default is in its page → **Default settings → Captions**, where **No captions** is one of the choices.

## Hashtags and captions

In **Resources → Branding**: **Hashtags** and **Captions** are two tabs of their own (the menu at the top), next to **Watermarks**.

![Captions & hashtags as cards, each with a ⋮ menu](../../static/graphics/guide/captions-hashtags.jpg)

**Captions & hashtags** in the left menu keeps texts you reuse: **hashtag sets** and **captions or lines** (a sign-off, a call to follow). Each is a card; **＋** adds one (name, kind and text, with a count of characters and hashtags), and its **⋮** menu has **Copy**, **Edit** and **Delete**. The bar filters, searches and sorts them. The studio starts with a few **examples** (marked *example*); **Remove examples** (on the Hashtags tab; 2026-12-18 it left the Captions tab) takes them all away, and they don't come back. Every caption, description and tags box in the studio (dashboards and Edit project) has **＃ Insert ▾**, which adds one where the cursor is; in a tags box, a hashtag set is added as plain comma-separated tags. Kept in `user-data/branding/library/`.
