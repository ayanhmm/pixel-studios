package pixelstudios.addons.autopilot.chat;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.dao.AutopilotData;
import pixelstudios.addons.autopilot.llm.AutopilotLlm;
import pixelstudios.addons.autopilot.tools.AutopilotContext;
import pixelstudios.addons.autopilot.tools.AutopilotDocumentFixes;
import pixelstudios.addons.autopilot.tools.AutopilotResources;
import pixelstudios.addons.autopilot.tools.AutopilotStoryFaults;
import pixelstudios.addons.autopilot.tools.AutopilotStudioSearch;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import static pixelstudios.addons.autopilot.chat.AutopilotChat.*;
import pixelstudios.util.Keys;
import pixelstudios.http.Response;
import pixelstudios.store.Records;
import pixelstudios.store.Store;
import pixelstudios.instructions.Instructions;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/** Auto-pilot: writing a whole video document with the writing model, then checking it. */
final class AutopilotWriteDocument {
    private AutopilotWriteDocument() {}

    /** (2026-12-17, owner) At most this many guides reach the writing model, each cut to this many characters. */
    static final int MAX_SEARCHES = 8;   // (2026-12-21: 5 before; one per card with several descriptions)
    static final int MAX_GUIDES = 5, GUIDE_CHARS = 30_000;

    /** The owner's always-given guides (Settings → Rules & prompts), gd- ids. */
    static List<String> writerGuides() {
        List<String> out = new ArrayList<>();
        for (Object o : Util.list(AutopilotData.settings().get(AutopilotKeys.WRITER_GUIDES))) { String g = String.valueOf(o).strip(); if (g.matches("gd-[a-z0-9]{4,16}") && !out.contains(g)) out.add(g); }
        return out;
    }

    /**
     * The guides given to the writing model in its first call: the owner's always-given ones first, then the ones this
     * chat read with read_guide (the owner's gd- guides and the format guides the writer may ask for), newest read last,
     * at most {@link #MAX_GUIDES}. video-json.md and rules.md are always given anyway.
     */
    static List<String> attachedGuides(Map<String, Object> c) {
        LinkedHashSet<String> ids = new LinkedHashSet<>(writerGuides());
        for (Map<String, Object> m : Util.maps(c.get(AutopilotKeys.MESSAGES)))
            for (Map<String, Object> k : Util.maps(m.get(AutopilotKeys.CALLS))) {
                if (!Util.str(k, Keys.NAME).equals("read_guide")) continue;
                Map<String, Object> args = Util.map(k.get(AutopilotKeys.ARGS));
                String g = (Util.str(args, Keys.NAME).isBlank() ? Util.str(args, Keys.ID) : Util.str(args, Keys.NAME)).strip();
                if (g.matches("gd-[a-z0-9]{4,16}") || AutopilotResources.FORMAT_GUIDES.contains(g)) ids.add(g);
            }
        List<String> out = new ArrayList<>(ids);
        return out.size() > MAX_GUIDES ? out.subList(0, MAX_GUIDES) : out;
    }

    static AutopilotTools.Out write(AutopilotContext ctx, Map<String, Object> a) throws IOException {
        Map<String, Object> c = ctx.c;
        String pid = Util.str(a, Keys.PROJECT_ID), rid = Util.str(a, Keys.VIDEO_ID), did = Util.str(a, AutopilotKeys.DRAFT_ID);
        Map<String, Object> start = null;
        if (!did.isBlank()) { start = ctx.draft(did); if (start == null) return AutopilotTools.Out.err("No draft " + did + " in this chat."); }
        else if (!rid.isBlank()) {
            Response r = AutopilotTools.api("GET", null, "reels", rid, "export");
            if (r.status() != 200) return AutopilotTools.Out.err(AutopilotTools.bad(r));
            start = Util.map(r.body());
        }
        StringBuilder guide = new StringBuilder();
        for (String f : List.of("video-json.md", "rules.md")) { String t = AutopilotResources.guideText(f); if (t != null) guide.append("\n\n=== ").append(f).append(" ===\n\n").append(t); }
        String owner = "";
        try { Path ui = Instructions.textPath(); if (Files.isRegularFile(ui)) owner = Util.cut(Files.readString(ui), 40_000); } catch (IOException ignored) { /* none */ }
        if (!AutopilotData.rules().isBlank()) owner += "\n\n# The owner's rules for Auto-pilot\n\n" + Util.cut(AutopilotData.rules(), 20_000);
        // (2026-12-09, owner) the project's own instructions and creation style picks (a video given alone: its project's)
        String forPid = pid;
        if (forPid.isBlank() && !rid.isBlank()) { Response rr = AutopilotTools.api("GET", null, "reels", rid); if (rr.status() == 200) forPid = Util.str(Util.map(rr.body()), Keys.PROJECT_ID); }
        String projectOwn = AutopilotResources.projectInstructions(forPid);
        String index = AutopilotResources.guideIndex();
        String resources = "";
        try { resources = AutopilotResources.studioResources(forPid, Util.str(a, AutopilotKeys.BRIEF) + " " + Util.str(a, AutopilotKeys.FIX)); } catch (IOException | RuntimeException e) { resources = "(The studio's resources couldn't be read: " + e.getMessage() + ")"; }
        // (2026-12-16, owner: model memory) the request is ordered fixed → changing: the instructions (the same for every draft: the
        // format first, then the owner's) are the standing text; what depends on the project and the brief (the project's own
        // instructions, the studio's resources, the brief itself) comes in the message, the brief last
        // (2026-12-17, owner: guides reach the writing model) the owner's always-given guides and the ones this chat read go
        // in the first call, so the writing model doesn't have to ask for them first
        List<String> read = new ArrayList<>();
        StringBuilder always = new StringBuilder(), chatRead = new StringBuilder();
        List<String> fixed = writerGuides();
        for (String gid : attachedGuides(c)) {
            String t = AutopilotResources.guideText(gid);
            if (t == null) continue;
            read.add(gid);
            (fixed.contains(gid) ? always : chatRead).append("\n=== ").append(gid).append(" ===\n\n").append(Util.cut(t, GUIDE_CHARS)).append("\n");
        }
        StringBuilder user = new StringBuilder();
        if (chatRead.length() > 0) user.append("# Guides this chat read (given to you, so don't ask for them)\n").append(chatRead).append("\n");
        if (!projectOwn.isBlank()) user.append("# The project's own instructions\n\n").append(Util.cut(projectOwn, 30_000)).append("\n\n");
        user.append("# The studio's resources\n\n").append(Util.cut(resources, 60_000)).append("\n\n");
        String briefText = "Write one Pixel Studios video document (JSON) for this brief.\n\nBrief: " + Util.str(a, AutopilotKeys.BRIEF) + "\n";
        if (!pid.isBlank()) {
            Response st = AutopilotTools.api("GET", null, Map.of(Keys.LIGHT, "1"), "state");
            for (Map<String, Object> p : Util.maps(Util.map(st.body()).get(Keys.PROJECTS))) if (Util.str(p, Keys.ID).equals(pid)) {
                List<Object> voices = new ArrayList<>(), images = new ArrayList<>();
                for (Map<String, Object> v : Util.maps(p.get(Keys.VOICES))) voices.add(Util.str(v, Keys.NAME));
                for (Map<String, Object> i : Util.maps(p.get(Keys.IMAGES))) images.add(Util.str(i, Keys.NAME) + " (" + Util.str(i, Keys.KIND) + ")");
                user.append("\nProject: ").append(Util.str(p, Keys.NAME)).append(" — ").append(Util.cut(Util.str(p, AutopilotKeys.TOPIC), 400)).append("\nIts voices: ").append(voices).append("\nIts images (cards): ").append(images).append("\n");
            }
        }
        user.append("\n").append(briefText);   // the brief last of what the project and the studio give
        if (start != null) user.append("\nStart from this document and keep what the brief doesn't change:\n").append(Util.cut(Json.write(start), 60_000)).append("\n");
        if (!Util.str(a, AutopilotKeys.FIX).isBlank()) user.append("\nChange this: ").append(Util.str(a, AutopilotKeys.FIX)).append("\n");
        user.append("\nReply with only the JSON document, nothing before or after it.");
        String sys = "You write Pixel Studios video documents exactly in the format below, following the owner's instructions (after the format), then the project's own instructions and the studio's resources (in the message).\n\n# The format\n" + Util.cut(guide.toString(), 120_000)
                + "\n\n# Use the whole studio (2026-12-09, the owner)\n\nWrite a complete video, not a bare outline: for every scene pick the template that fits it best (and change its settings where the scene needs it), "
                + "give it its pictures (cards or Catalog images, with variants, layers and morphs), its cast and movements, its voice (emotion, intensity, speed, pause_after, direction for voice models that act, voice_pick from this project's voice cards), "
                + "sound effects and music from the Catalog (background_music {track, volume 8–15, a percent: low under the voice}; a sound effect at the word that names it, low under the voice; find both by meaning with need_search source audio), background elements or a background video, on-screen text and captions, camera and transitions, and the brand (watermarks) when the project has one. "
                + "Name only ids from the lists given with the brief; a picture that's missing becomes a card with Generate settings (gen.via from the generators). Follow the project's creation style.\n\n"
                + "Characters act (2026-12-09, found testing: six scenes of three characters with no movement at all): every scene that shows a character gives each one a cast.characters entry, "
                + "the one speaking (and only that one) talking and the others reacting (a pose, a nod, breathe, a gesture), of the picture's type (rigged-2d for drawings, 3d for 3D characters). "
                + "A scene's cast is {\"characters\": [one entry per images.characters, in the same order, with no id or name], \"things\": {\"items\": [...]}}; a character entry has only "
                + "x (0–100, its centre), size, lift, faces (left/right), talks (true only for the one character actually speaking in that scene, never for the others; a narrator's voice alone moves nobody's mouth, so leave talks out when nobody on screen speaks), moves (ids from the list Movements for a cast member's moves, of the picture's type; talk, nod, blink, idle are actions, never moves), pose (a pose id), enter/exit ({style, duration}), delay, z. "
                + "Several characters together: two-characters for two; for three or more give each cast character x, size and lift so they stand side by side without overlapping (three at x 18, 50, 82, size about 30), facing each other. "
                + "Characters the owner names to be together appear together in at least one scene. "
                + "A voices entry's model is the id (lm-…) of a voice model listed under Models on this Mac, never a made-up name, and its voice is picked by the notes under Voices of that model (how it sounds, what it suits); leave voices out to use the project's own. "
                + "No emoji-like pictures (2026-12-09, the owner): the Catalog pictures marked [icon] (the \"(bold)\" glow props: balance scale, lotus, brain, clock…) look like emojis; never put them in a scene unless the owner names one. "
                + (guide.indexOf("\"cover\"") >= 0 ? "Covers (2026-12-09, the owner: write covers too): every video gets a cover (the video's cover design) and one or two more in covers. "
                + "A cover is {way: \"layout\", template: a cover template id (cv-big-title, cv-hero, cv-face-off, cv-band or cv-trio), size: {w, h, preset}, layout: {bg: \"frame\" or \"place\", dim: 20–40, title: {x, y, w, size, color, outline, caps}, chars: [{x, y, h, pic: a picture of this video by name, rot?: a turn of -180 to 180 degrees (clockwise; leave it out unless a tilt helps the look), turn? and tilt?: only for a 3D character, -180 to 180 degrees round and -90 to 90 tipped}]}, title: the hook in at most 6 words, frame: a second where the story shows}. "
                + "Sizes: cover = the video's own shape (vertical: 1080×1920 yt-shorts; landscape: 1280×720 yt-thumb); covers = 1–2 others with a name each (at most 40 characters: \"YouTube thumbnail\" 1280×720 yt-thumb, \"Instagram post\" 1080×1080 ig-post). "
                + "Put the video's main character(s), at most three, in chars by picture name, side by side without overlapping (one: x 70; two: x 30 and 70; three: x 20, 50, 80; y 95, h about 60–80); a light title colour with a dark outline over a dimmed background, never covering the faces. " : "")
                + "Tell the story with characters acting it (2D rigged characters or 3D objects from the Catalog, with movements), places, and props drawn in the video's style (a card with Generate settings, or a Catalog drawing that isn't an icon)."
                + "\n\n# More format guides\n\nThe format guides " + AutopilotResources.FORMAT_GUIDES + " explain templates and their settings, cast, slots, sfx and elements (templates.md), pictures, rigged parts, movements, variants and 3D (media.md), voices and the voice studio (local-models.md). "
                + "Reply first with only {\"need_guides\": [names or gd- ids]} (at most 5 in all, counting the guides already given) when you need one to use a resource well; you'll be given them, then write the document. Never ask for a guide you were already given."
                + "\n\n# Searching the studio (2026-12-16, the owner)\n\nThe lists with the brief are short. To find more (a Catalog picture, sound or video, a movement, pose, template, block, ready-made shape, guide, instruction or creation style), "
                + "ask in that same first reply with {\"need_search\": [{\"source\": a source id, \"q\": what you need in plain words}]} (at most 8; source left out searches everything); you'll be given the matches (id, name, what it says), then write the document. "
                + "Sources the owner put in the semantic index are searched by meaning, so describe what you need in plain words, not only its tags. For each character, place, thing, background video and sound the video needs (2026-12-21, the owner), "
                + "search it several ways at once: {\"source\": \"images\", \"for\": the card's name, \"qs\": [2 to 4 descriptions: its name, how it looks or sounds, what it does, the mood]}; you'll be given the candidates put together, those found by more descriptions and closer first: pick the one that fits best (a close one rather than a near copy), or give the card Generate settings when none does. "
                + "Sources: " + AutopilotResources.searchSources() + ".";
        sys += "\n\n# The owner's instructions\n\n" + owner;
        if (always.length() > 0) sys += "\n\n# Guides the owner always gives you (follow them)\n" + always;
        if (!index.isBlank()) sys += "\n\n# The owner's guides (index only)\n\nHow-tos and skills the owner wrote. If any fits this brief (its \"when\"), for example a Story writing guide for a short, "
                + "ask for it the same way ({\"need_guides\": [\"gd-…\"]}). If none is needed, write the document straight away.\n\n" + Util.cut(index, 20_000);
        List<Map<String, Object>> msgs = new ArrayList<>(List.of(Util.obj(Keys.ROLE, "user", Keys.TEXT, user.toString())));
        AutopilotLlm.Answer ans = ctx.llm("writing", a2 -> jsonIn(a2.text()) == null ? "it didn't give a JSON document" : null, new AutopilotLlm.Ask(sys, msgs, List.of(), 16_000));
        Map<String, Object> doc = jsonIn(ans.text());
        if (doc != null && asks(doc) && !doc.containsKey(Keys.SCENES) && !doc.containsKey(Keys.CLIPS)) {   // it asked for guides or searches: give them, once
            StringBuilder given = new StringBuilder("Here is what you asked for. Now write the document; reply with only the JSON document.\n");
            int searched = 0;
            for (Map<String, Object> want : Util.maps(doc.get(AutopilotKeys.NEED_SEARCH))) {   // (2026-12-16) searches instead of whole lists
                String q = Util.str(want, Keys.Q).isBlank() ? Util.str(want, Keys.QUERY) : Util.str(want, Keys.Q);
                List<String> qs = new ArrayList<>();
                for (Object o : Util.list(want.get("qs"))) if (o != null && !String.valueOf(o).isBlank()) qs.add(String.valueOf(o));
                if ((q.isBlank() && qs.isEmpty()) || searched >= MAX_SEARCHES) continue;
                searched++;
                if (!qs.isEmpty()) {   // (2026-12-21) several descriptions of one card, put together
                    if (!q.isBlank()) qs.add(0, q);
                    String src = Util.str(want, Keys.SOURCE).isBlank() ? "images" : Util.str(want, Keys.SOURCE);
                    given.append("\n=== best ").append(src).append(" for ").append(Util.cut(Util.str(want, "for").isBlank() ? qs.get(0) : Util.str(want, "for"), 80)).append(" ===\n")
                            .append(AutopilotStudioSearch.best(qs, src, List.of(), "", 6)).append("\n");
                    continue;
                }
                given.append("\n=== search ").append(Util.str(want, Keys.SOURCE).isBlank() ? "everything" : Util.str(want, Keys.SOURCE)).append(": ").append(Util.cut(q, 120)).append(" ===\n")
                        .append(AutopilotStudioSearch.find(q, Util.str(want, Keys.SOURCE), 10)).append("\n");
            }
            int before = read.size();
            boolean already = false;
            for (Object g : Util.list(doc.get(AutopilotKeys.NEED_GUIDES))) {
                String gid = String.valueOf(g).strip();
                if (read.contains(gid)) { already = true; given.append("\n(").append(gid).append(" was given to you already, above.)\n"); continue; }
                if (read.size() >= MAX_GUIDES || !(gid.matches("gd-[a-z0-9]{4,16}") || AutopilotResources.FORMAT_GUIDES.contains(gid))) continue;
                String t = AutopilotResources.guideText(gid);
                if (t != null) { read.add(gid); given.append("\n=== ").append(gid).append(" ===\n\n").append(Util.cut(t, GUIDE_CHARS)).append("\n"); }
            }
            if (read.size() == before && !already && !Util.list(doc.get(AutopilotKeys.NEED_GUIDES)).isEmpty())
                given.append(read.size() >= MAX_GUIDES ? "\n(You have " + MAX_GUIDES + " guides already, the most there can be.)\n" : "\n(None of those guides exist.)\n");
            msgs.add(Util.obj(Keys.ROLE, "assistant", Keys.TEXT, ans.text()));
            msgs.add(Util.obj(Keys.ROLE, "user", Keys.TEXT, given.toString()));
            ans = ctx.llm("writing", a2 -> { Map<String, Object> d2 = jsonIn(a2.text()); return d2 == null || asks(d2) ? "it didn't give a JSON document" : null; }, new AutopilotLlm.Ask(sys, msgs, List.of(), 16_000));
            doc = jsonIn(ans.text());
            if (doc != null && asks(doc)) doc = null;
        }
        if (doc == null) return AutopilotTools.Out.err("The writing model didn't give a JSON document. Its answer began: " + Util.cut(ans.text(), 400));
        boolean tall = tall(forPid);
        String voiceFix = AutopilotDocumentFixes.cleanCasts(doc) + AutopilotDocumentFixes.keepOnScreen(doc, tall) + AutopilotDocumentFixes.fixVoiceModels(doc) + AutopilotDocumentFixes.stillCharacters(doc) + AutopilotDocumentFixes.coverNote(doc);
        List<String> icons = AutopilotDocumentFixes.iconsIn(doc);
        if (!icons.isEmpty()) {   // (2026-12-09) the owner dislikes emoji-like icon props: one rewrite without them
            msgs.add(Util.obj(Keys.ROLE, "assistant", Keys.TEXT, ans.text()));
            msgs.add(Util.obj(Keys.ROLE, "user", Keys.TEXT, "These pictures are emoji-like icons the owner doesn't want: " + String.join(", ", icons)
                    + ". Write the whole document again without them: show those ideas with the characters acting, the place, or a prop drawn in the video's style (a card with Generate settings). Reply with only the JSON document."));
            AutopilotLlm.Answer again = ctx.llm("writing", a2 -> jsonIn(a2.text()) == null ? "it didn't give a JSON document" : null, new AutopilotLlm.Ask(sys, msgs, List.of(), 16_000));
            Map<String, Object> d2 = jsonIn(again.text());
            if (d2 != null && !asks(d2)) { doc = d2; voiceFix = AutopilotDocumentFixes.cleanCasts(doc) + AutopilotDocumentFixes.keepOnScreen(doc, tall) + AutopilotDocumentFixes.fixVoiceModels(doc) + AutopilotDocumentFixes.stillCharacters(doc) + AutopilotDocumentFixes.coverNote(doc); icons = AutopilotDocumentFixes.iconsIn(doc); }
        }
        String id = did.isBlank() ? "dr-" + Util.hex(3) : did;
        // (2026-12-09, found testing: a cast written with "name" keys was left out of every scene, and the video was made
        // without any movement) what the studio's check would leave out goes back to the writing model once
        Response r = pid.isBlank() && rid.isBlank() ? null : checkDoc(pid, rid, did, doc);
        String again = "";
        List<String> lossy = r != null && r.status() == 200 ? AutopilotDocumentFixes.lossy(Util.map(r.body())) : List.of();
        // (2026-12-24, found in a real run: told "86 words, about 43 seconds", the chat model made the video anyway) a new draft
        // that would make a weak video goes back too, in the same one rewrite; a change to an existing one is the owner's words
        boolean fresh = start == null;
        String asked = Util.str(a, AutopilotKeys.BRIEF);
        List<String> weak = fresh ? AutopilotStoryFaults.in(doc, asked, tall) : List.of();
        if (!lossy.isEmpty() || !weak.isEmpty()) {
            msgs.add(Util.obj(Keys.ROLE, "assistant", Keys.TEXT, Json.write(doc)));
            msgs.add(Util.obj(Keys.ROLE, "user", Keys.TEXT, (lossy.isEmpty() ? "" : "The studio's check would leave these out of the video: " + String.join(" | ", lossy) + ". ")
                    + (weak.isEmpty() ? "" : "These make it a weaker video: " + String.join(" | ", weak) + ". ") + "Write the whole document again with them fixed, keeping everything else. Reply with only the JSON document."));
            Map<String, Object> d3 = null;
            try { d3 = jsonIn(ctx.llm("writing", a2 -> jsonIn(a2.text()) == null ? "it didn't give a JSON document" : null, new AutopilotLlm.Ask(sys, msgs, List.of(), 16_000)).text()); }
            catch (IllegalStateException e) { if (!lossy.isEmpty()) throw e; }   // no model could rewrite it now: a draft that is only weak is kept, its faults told below
            if (d3 != null && !asks(d3)) {
                String vf3 = AutopilotDocumentFixes.cleanCasts(d3) + AutopilotDocumentFixes.keepOnScreen(d3, tall) + AutopilotDocumentFixes.fixVoiceModels(d3) + AutopilotDocumentFixes.stillCharacters(d3) + AutopilotDocumentFixes.coverNote(d3);
                Response r3 = checkDoc(pid, rid, did, d3);
                List<String> lossy3 = r3.status() == 200 ? AutopilotDocumentFixes.lossy(Util.map(r3.body())) : lossy;
                List<String> weak3 = fresh ? AutopilotStoryFaults.in(d3, asked, tall) : List.of();
                int better = lossy.size() + weak.size() - lossy3.size() - weak3.size();
                if (better > 0 && lossy3.size() <= lossy.size()) {
                    doc = d3; r = r3; voiceFix = vf3; icons = AutopilotDocumentFixes.iconsIn(doc);
                    weak = weak3;
                    again = " It was written again once to fix " + better + " thing(s) the check would have left out or that make a weaker video.";
                }
            }
        }
        synchronized (AutopilotData.LOCK) {
            Map<String, Object> drafts = Util.map(c.get(AutopilotKeys.DRAFTS));
            drafts.put(id, doc);
            c.put(AutopilotKeys.DRAFTS, drafts);
            save(c);
        }
        String head = "Draft " + id + ": “" + Util.str(doc, Keys.TITLE) + "”, " + Math.max(Util.list(doc.get(Keys.SCENES)).size(), Util.list(doc.get(Keys.CLIPS)).size()) + " scenes."
                + (read.isEmpty() ? "" : " The writing model had the guides " + String.join(", ", read) + ".")
                + (projectOwn.isBlank() ? "" : " It followed the project's own instructions.")
                + voiceFix + again + AutopilotDocumentFixes.spokenLength(doc)
                + (weak.isEmpty() ? "" : " STILL WEAK, fix before you create the video: " + String.join(" | ", weak) + ".")
                + (icons.isEmpty() ? "" : " It still uses emoji-like icon pictures the owner dislikes (" + String.join(", ", icons) + "): give a fix to replace them.");
        String coverBad = r != null && r.status() == 200 ? AutopilotDocumentFixes.coverNote(doc, Util.map(r.body())) : "";   // (2026-12-15) a cover the check would leave out
        if (!coverBad.isEmpty() && !voiceFix.contains("Exact shape")) head += coverBad;
        if (r == null) return AutopilotTools.Out.ok(head + " Not checked (no project or video given): use check_video_document.");
        return AutopilotTools.Out.ok(head + " Check: " + (r.status() == 200 ? AutopilotResources.issues(Util.map(r.body())) : AutopilotTools.bad(r)));
    }

    /** Whether a project's videos are vertical (they are unless it says landscape). */
    private static boolean tall(String pid) {
        synchronized (Store.LOCK) { Map<String, Object> p = Store.PROJECTS.get(pid); return p == null || !Records.projectFormat(p).equals("landscape"); }
    }

    static Response checkDoc(String pid, String rid, String did, Map<String, Object> doc) throws IOException {
        return !rid.isBlank() && did.isBlank() ? AutopilotTools.api("POST", Util.obj(Keys.DOC, doc), "reels", rid, "import") : AutopilotTools.api("POST", Util.obj(Keys.PROJECT_ID, pid, Keys.DOC, doc), "reels", "import");
    }

    /* The first JSON object in a model's answer (```json fences and words around it allowed), or null. */
    /** Whether the writing model's answer asks for guides or searches (need_guides, need_search) rather than being a document. */
    static boolean asks(Map<String, Object> d) { return d.containsKey(AutopilotKeys.NEED_GUIDES) || d.containsKey(AutopilotKeys.NEED_SEARCH); }

    static Map<String, Object> jsonIn(String text) {
        String t = text.strip().replaceAll("(?s)^```(?:json)?\\s*", "").replaceAll("(?s)\\s*```$", "");
        int a = t.indexOf('{'), b = t.lastIndexOf('}');
        if (a < 0 || b <= a) return null;
        try { Object o = Json.parse(t.substring(a, b + 1)); return o instanceof Map<?, ?> ? Util.map(o) : null; } catch (RuntimeException e) { return null; }
    }
}
