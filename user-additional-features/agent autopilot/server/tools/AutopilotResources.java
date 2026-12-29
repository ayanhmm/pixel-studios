package pixelstudios.addons.autopilot.tools;

import pixelstudios.connections.api.ConnectionKeys;
import pixelstudios.addons.autopilot.api.AutopilotKeys;
import static pixelstudios.addons.autopilot.tools.AutopilotTools.*;
import static pixelstudios.addons.autopilot.tools.AutopilotDocumentFixes.*;
import pixelstudios.util.Keys;
import pixelstudios.http.Response;
import pixelstudios.imports.api.ImportKeys;
import pixelstudios.addons.AddOns;
import pixelstudios.store.Store;
import pixelstudios.instructions.Instructions;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Auto-pilot: the guides, and what a video can use, as short text for a model. */
public final class AutopilotResources {
    private AutopilotResources() {}

    /**
     * The owner's guides, then the ones that come with Auto-pilot (resources/guides/gd-….md, 2026-12-27) whose id the owner
     * has none of: a starter workflow can name a guide in every studio, and the owner's own copy of it always wins.
     */
    public static List<Map<String, Object>> guides() throws IOException {
        List<Map<String, Object>> out = new ArrayList<>(Util.maps(Util.map(api("GET", null, "guides").body()).get(Keys.GUIDES)));
        Path d = AddOns.folder("agent-autopilot").resolve("resources").resolve("guides");
        if (Files.isDirectory(d)) try (var ds = Files.newDirectoryStream(d, "gd-*.md")) {
            for (Path f : ds) {
                String id = f.getFileName().toString().replaceFirst("\\.md$", ""), text = Files.readString(f);
                if (out.stream().anyMatch(x -> Util.str(x, Keys.ID).equals(id))) continue;
                String[] p = text.split("\\R\\R", 3);   // # title, when to read it, the text
                if (p.length == 3) out.add(Util.obj(Keys.ID, id, Keys.TITLE, p[0].replaceFirst("^#\\s*", "").strip(), Keys.WHEN, p[1].replaceAll("^_Read it when |_$", "").strip(), Keys.TEXT, p[2].strip()));
            }
        }
        return out;
    }

    /** A guide file for agents (main.md…) or one of the owner's guides (gd-…): used by the guides' tools and by the writing model. */
    public static String guideText(String name) throws IOException {
        if (name.matches("gd-[a-z0-9]{4,16}")) {
            for (Map<String, Object> x : guides()) if (Util.str(x, Keys.ID).equals(name)) return "# " + Util.str(x, Keys.TITLE) + "\n\n" + Util.str(x, Keys.TEXT);
            return null;
        }
        Path dir = AddOns.agentDocs();
        if (dir == null || !name.matches("[a-z0-9-]{1,60}\\.md")) return null;
        Path f = dir.resolve(name);
        return Files.isRegularFile(f) ? Files.readString(f) : null;
    }

    /** The studio's format guides the writing model may ask for by name, besides video-json.md and rules.md it always gets. */
    public static final List<String> FORMAT_GUIDES = List.of("templates.md", "media.md", "local-models.md", "scripts.md", "lessons.md", "main.md");

    public static String studioResources(String pid) throws IOException { return studioResources(pid, ""); }

    /**
     * (2026-12-12) the Catalog pictures
     * the project's videos already use come first, then the ones that match the brief (AutopilotCatalogMatch), then the rest: the
     * list stops at 300, and it used to be the first 300 in the Catalog's own order, so a big Catalog hid what fit.
     */
    public static String studioResources(String pid, String brief) throws IOException {
        Map<String, Object> st = Util.map(api("GET", null, Map.of(Keys.LIGHT, "1"), "state").body());
        // (2026-12-16, owner: "ask him to search the index rather than sending the entire index in the prompts") a list
        // the semantic index reads is cut short: the rest is found by searching (search_studio, the writer's need_search)
        List<String> idx = indexedSources();
        int images = idx.contains("images") ? 60 : 300, audio = idx.contains("audio") ? 60 : 300, videos = idx.contains("videos") ? 30 : 80;
        StringBuilder b = new StringBuilder();
        if (!idx.isEmpty()) b.append("(Searched by meaning: ").append(String.join(", ", idx)).append(". Those lists below are short; search for the rest by what you need: search_studio, or the writing model's need_search.)\n\n");
        Map<String, Object> t = Util.map(st.get(Keys.TEMPLATES));
        b.append("## Templates (scene → template)\n");
        for (Map<String, Object> x : Util.maps(t.get(Keys.TEMPLATES)))
            b.append("- ").append(Util.str(x, Keys.ID)).append(": ").append(Util.str(x, Keys.NAME)).append(Util.truthy(x, Keys.BUILTIN) ? "" : " (the owner's)").append(" — ").append(Util.cut(Util.str(x, Keys.NOTE), 160))
             .append(" needs ").append(Json.write(x.get(Keys.NEEDS))).append("\n");
        b.append("\n## Blocks by slot (a template's parts; a scene can change its template's settings)\n");
        Map<String, List<String>> bySlot = new LinkedHashMap<>();
        for (Map<String, Object> x : Util.maps(t.get(Keys.BLOCKS))) bySlot.computeIfAbsent(Util.str(x, Keys.KIND), k -> new ArrayList<>()).add(Util.str(x, Keys.ID) + " (" + Util.cut(Util.str(x, Keys.NAME), 40) + ")");
        for (Map.Entry<String, List<String>> e : bySlot.entrySet()) b.append("- ").append(e.getKey()).append(": ").append(String.join(", ", e.getValue())).append("\n");
        b.append(videoStyles(st));
        for (Map<String, Object> p : Util.maps(st.get(Keys.PROJECTS))) if (Util.str(p, Keys.ID).equals(pid)) {
            b.append("\n## This project's voice cards (voice_pick)\n");
            for (Map<String, Object> v : Util.maps(p.get(Keys.VOICES))) b.append("- ").append(Util.str(v, Keys.ID)).append(": ").append(Util.str(v, Keys.NAME)).append(" ").append(Util.cut(Json.write(Util.clean(new LinkedHashMap<>(v))), 200)).append("\n");
            if (Util.maps(p.get(Keys.VOICES)).isEmpty()) b.append("(none: scenes use the project's default voice; leave voice_pick out)\n");
            b.append("This project's cards (characters, places, things): ");
            List<String> cards = new ArrayList<>();
            for (Map<String, Object> i : Util.maps(p.get(Keys.IMAGES))) cards.add(Util.str(i, Keys.ID) + " " + Util.str(i, Keys.NAME) + " (" + Util.str(i, Keys.KIND)
                    + (Util.truthy(i, Keys.IMAGE) ? "" : i.get(Keys.GEN) instanceof Map ? ", generated at Compile" : ", no picture yet") + ")");
            b.append(cards.isEmpty() ? "none" : String.join("; ", cards)).append("\n");
        }
        b.append(deliveries(st, pid));
        // (2026-12-09, found testing: a writer put "talk", "nod" and "idle" in a cast's moves; those are actions, not movements
        // made of steps, so every scene's cast was left out) only movements made of steps go in moves, by type
        Map<String, List<String>> byType = new LinkedHashMap<>();
        List<String> actions = new ArrayList<>();
        for (Map<String, Object> x : Util.maps(st.get(Keys.MOVEMENTS))) {
            String line = Util.str(x, Keys.ID) + " (" + Util.cut(Util.str(x, Keys.NAME), 30) + ")";
            if (Util.truthy(x, Keys.ACTION)) actions.add(line);
            else byType.computeIfAbsent(Util.str(x, Keys.TYPE).isBlank() ? "rigged-2d" : Util.str(x, Keys.TYPE), k -> new ArrayList<>()).add(line);
        }
        b.append("\n## Movements for a cast member's moves (made of steps; only these ids go in moves, of the picture's type)\n");
        for (Map.Entry<String, List<String>> e : byType.entrySet()) b.append("- ").append(e.getKey()).append(": ").append(String.join(", ", e.getValue())).append("\n");
        b.append("\n## Actions (never in moves: talks: true makes the speaker talk and blink; a cast block such as talking, wave-hello or walk-in does the others)\n")
         .append(String.join(", ", actions)).append("\n");
        List<String> asp = new ArrayList<>();
        for (Map<String, Object> x : Util.maps(st.get(Keys.ASPECTS))) asp.add(Util.str(x, Keys.ID));
        b.append("\n## Movable aspects (named parts a drawing may have)\n").append(String.join(", ", asp)).append("\n");
        b.append("\n## Catalog → Images (Catalog image ids; 3D = a .glb model, rigged = has movable parts, icon = emoji-like, don't use)\n");
        int n = 0;
        for (Map<String, Object> x : ranked(st, pid, brief)) {
            if (n++ >= images) { b.append(idx.contains("images") ? "… and more: search for them by meaning (search_studio source images, or need_search)\n" : "… and more: search_catalog finds them (by words and tags)\n"); break; }
            List<String> flags = new ArrayList<>();
            if (Util.truthy(x, Keys.MODEL)) flags.add("3D");
            if (!Util.list(x.get(Keys.RIG)).isEmpty()) flags.add("rigged");
            if (Util.truthy(x, Keys.LOTTIE)) flags.add("lottie");
            if (icon(x)) flags.add("icon");
            List<String> vs = new ArrayList<>();
            for (Map<String, Object> v : Util.maps(x.get(Keys.VARIANTS))) vs.add(Util.str(v, Keys.NAME));
            b.append("- ").append(Util.str(x, Keys.ID)).append(": ").append(Util.cut(Util.str(x, Keys.NAME), 60)).append(flags.isEmpty() ? "" : " [" + String.join(", ", flags) + "]")
             .append(Util.list(x.get(Keys.TAGS)).isEmpty() ? "" : " tags " + Util.list(x.get(Keys.TAGS))).append(vs.isEmpty() ? "" : " variants " + vs).append("\n");
        }
        b.append("\n## Catalog → Audios (sfx and music by id)\n");
        n = 0;
        for (Map<String, Object> x : Util.maps(st.get(Keys.AUDIO))) {
            if (Util.list(x.get(Keys.TAGS)).contains("scene voice")) continue;
            if (n++ >= audio) { b.append(idx.contains("audio") ? "… and more: search for them by meaning (search_studio source audio, or need_search)\n" : "… and more: search_catalog finds them\n"); break; }
            b.append("- ").append(Util.str(x, Keys.ID)).append(": ").append(Util.cut(Util.str(x, Keys.NAME), 60)).append(" (").append(Util.str(x, Keys.KIND)).append(Util.num(x, Keys.DURATION) > 0 ? String.format(java.util.Locale.ROOT, ", %.1f s", Util.num(x, Keys.DURATION)) : "").append(")\n");
        }
        List<String> vids = new ArrayList<>();
        int allVids = Util.maps(st.get(Keys.VIDEOS)).size();
        for (Map<String, Object> x : Util.maps(st.get(Keys.VIDEOS))) if (vids.size() < videos) vids.add(Util.str(x, Keys.ID) + " " + Util.cut(Util.str(x, Keys.NAME), 40));
        b.append("\n## Catalog → Videos (scene backgrounds)\n").append(vids.isEmpty() ? "none" : String.join("; ", vids))
         .append(allVids > vids.size() ? "; … and " + (allVids - vids.size()) + " more: " + (idx.contains("videos") ? "search for them by meaning (search_studio source videos, or need_search)" : "search_catalog finds them") : "").append("\n");
        List<String> wm = new ArrayList<>();
        for (Map<String, Object> x : Util.maps(st.get(Keys.WATERMARKS))) wm.add(Util.str(x, Keys.ID) + " " + Util.cut(Util.str(x, Keys.NAME), 40) + " (" + Util.str(x, Keys.KIND) + ")");
        b.append("\n## Watermarks (brand)\n").append(wm.isEmpty() ? "none" : String.join("; ", wm)).append("\n");
        List<String> gens = new ArrayList<>();
        for (Map<String, Object> x : Util.maps(st.get(Keys.GENERATORS))) gens.add(Util.str(x, Keys.ID) + " (" + Util.str(x, Keys.MEDIUM) + ", " + Util.str(x, Keys.KIND) + ")");
        b.append("\n## Generators (a card's gen.via)\n").append(String.join(", ", gens)).append("\n");
        List<String> lm = new ArrayList<>();
        for (Map<String, Object> x : Util.maps(st.get(Keys.LOCAL_MODELS))) lm.add(Util.str(x, Keys.ID) + " " + Util.str(x, Keys.NAME) + " (" + Util.str(x, Keys.ROLE) + ", " + Util.str(x, Keys.STATUS) + ")");
        b.append("\n## Models on this Mac\n").append(lm.isEmpty() ? "none" : String.join("; ", lm)).append("\n");
        // (2026-12-27) each voice model's voices with the owner's usage notes, so a voice is picked by how it sounds
        for (Map<String, Object> x : Util.maps(st.get(Keys.LOCAL_MODELS))) if (Util.str(x, Keys.ROLE).equals("voice"))
            b.append("\n## Voices of ").append(Util.str(x, Keys.ID)).append(" ").append(Util.str(x, Keys.NAME)).append("\n").append(String.join(", ", Util.list(x.get(Keys.VOICES)).stream().map(String::valueOf).toList())).append("\n")
             .append(Util.cut(Util.str(x, ConnectionKeys.USAGE_NOTES), 3500)).append("\n");
        return b.toString();
    }

    /** (2026-12-27) The video styles add-on's styles, each with its settings and what they may be, so an agent never has to
     *  guess a style's id or a setting's name; "" without the add-on. */
    static String videoStyles(Map<String, Object> st) {
        StringBuilder b = new StringBuilder();
        for (Map<String, Object> x : Util.maps(st.get(Keys.ADDONS))) {
            Map<String, Object> v = Util.map(x.get(Keys.VIDEO_STYLE));
            if (v.isEmpty()) continue;
            List<String> set = new ArrayList<>();
            for (Map<String, Object> s : Util.maps(v.get(Keys.SETTINGS))) {
                String may = s.get("options") instanceof List<?> o ? String.join("|", o.stream().map(String::valueOf).toList())
                        : s.containsKey("min") ? s.get("min") + "–" + s.get("max") : Util.str(s, "type").equals("toggle") ? "true|false" : "#colour";
                set.add(Util.str(s, "key") + " " + may + " (" + s.get("default") + ")");
            }
            b.append("- ").append(Util.str(x, Keys.ID)).append(": ").append(Util.str(x, Keys.NAME)).append(Util.str(v, "works").equals("artwork") ? " [best with artwork made for it]" : Util.str(v, "works").equals("3d") ? " [for 3D scenes: changes only a scene whose picture behind is a 3D scene]" : "")
             .append(" — ").append(Util.cut(Util.str(x, Keys.WHAT), 170)).append(" Settings: ").append(String.join("; ", set)).append("\n");
        }
        return b.isEmpty() ? "" : "\n## Video styles (video_style on a template or a scene; none = no style; video_style_settings takes only what differs from the default in brackets)\n" + b;
    }

    /** The search sources the semantic index reads (searched by meaning); [] without the semantic search add-on, without
     *  an embedder, or when the studio's search can't say. */
    public static List<String> indexedSources() {
        try {
            Response r = api("GET", null, "search", "sources");
            List<String> out = new ArrayList<>();
            if (r.status() == 200) for (Map<String, Object> s : Util.maps(Util.map(r.body()).get("sources"))) if (Util.truthy(s, "indexed")) out.add(Util.str(s, Keys.ID));
            return out;
        } catch (IOException | RuntimeException e) { return List.of(); }
    }

    /** Every search source as "id (by meaning)" or "id", for a model's prompt. */
    public static String searchSources() {
        try {
            Response r = api("GET", null, "search", "sources");
            List<String> out = new ArrayList<>();
            if (r.status() == 200) for (Map<String, Object> s : Util.maps(Util.map(r.body()).get("sources"))) out.add(Util.str(s, Keys.ID) + (Util.truthy(s, "indexed") ? " (by meaning)" : ""));
            return out.isEmpty() ? "images, audio, videos" : String.join(", ", out);
        } catch (IOException | RuntimeException e) { return "images, audio, videos"; }
    }

    /** Catalog pictures, best for this project and brief first: the ones its cards and its videos' cards use, then by how
     *  well they match the brief's words, then the rest in the Catalog's order. Hidden ones are left out. */
    static List<Map<String, Object>> ranked(Map<String, Object> st, String pid, String brief) {
        java.util.Set<String> used = new java.util.HashSet<>();
        for (Map<String, Object> p : Util.maps(st.get(Keys.PROJECTS))) if (Util.str(p, Keys.ID).equals(pid)) for (Map<String, Object> c : Util.maps(p.get(Keys.IMAGES))) used.add(Util.str(c, Keys.LIBRARY));
        for (Map<String, Object> r : Util.maps(st.get(Keys.REELS))) if (!pid.isBlank() && Util.str(r, Keys.PROJECT_ID).equals(pid)) for (Map<String, Object> c : Util.maps(r.get(Keys.IMAGES))) used.add(Util.str(c, Keys.LIBRARY));
        List<String> words = AutopilotCatalogMatch.words(brief);
        List<Map<String, Object>> all = new ArrayList<>();
        Map<Map<String, Object>, Integer> score = new java.util.IdentityHashMap<>();
        for (Map<String, Object> x : Util.maps(st.get(Keys.IMAGES))) {
            if (Util.truthy(x, Keys.HIDDEN)) continue;
            all.add(x);
            score.put(x, (used.contains(Util.str(x, Keys.ID)) ? 1000 : 0) + AutopilotCatalogMatch.score(x, words));
        }
        all.sort((p, q) -> score.get(q) - score.get(p));   // stable: equal ones keep the Catalog's order
        return all;
    }

    /** (2026-12-09, owner) The owner's own guides as an index only (id, group, title, when to use it): the models get this
     *  and ask for a guide when they need it (read_guide, or the writing model's need_guides), instead of every guide's text. */
    public static String guideIndex() {
        try {
            StringBuilder sb = new StringBuilder();
            for (Map<String, Object> x : Util.maps(Util.map(api("GET", null, "guides").body()).get(Keys.GUIDES))) {
                sb.append("- ").append(Util.str(x, Keys.ID)).append(": ");
                if (!Util.str(x, Keys.GROUP).isBlank()) sb.append("[").append(Util.str(x, Keys.GROUP)).append("] ");
                sb.append(Util.str(x, Keys.TITLE));
                if (!Util.str(x, Keys.WHEN).isBlank()) sb.append(" (when: ").append(Util.cut(Util.str(x, Keys.WHEN), 200)).append(")");
                sb.append("\n");
            }
            return sb.toString();
        } catch (IOException | RuntimeException e) { return ""; }
    }

    /** (2026-12-09, owner) A project's own instructions and its Creation style picks (its page → User instructions), as the
     *  agents' project-instructions/<id>.md has them; "" for no such project. */
    public static String projectInstructions(String pid) {
        if (pid == null || pid.isBlank()) return "";
        synchronized (Store.LOCK) { return Store.PROJECTS.containsKey(pid) ? Instructions.projectText(pid) : ""; }
    }

    /** A check's summary and issues, as a tool's answer. */
    public static String issues(Map<String, Object> body) {
        Map<String, Object> o = Util.obj(Keys.SUMMARY, body.get(Keys.SUMMARY), Keys.ISSUES, body.get(Keys.ISSUES));
        if (body.containsKey(Keys.BLOCKED)) o.put(Keys.BLOCKED, body.get(Keys.BLOCKED));
        // (2026-12-09, found testing: a model rewrote a draft four times for issues that had default fixes, then never created it)
        int lost = lossy(body).size(), all = Util.maps(body.get(Keys.ISSUES)).size();
        List<String> empty = emptyCards(body);
        Object blk = body.get(Keys.BLOCKED);
        String note = !(blk == null || blk.equals(Boolean.FALSE) || String.valueOf(blk).isBlank()) ? "\nSomething blocks creating it (blocked): fix that first."
                : all == 0 ? "\nNo issues: it can be created."
                : (lost > 0 ? "\n" + lost + " issue(s) would leave something out (their problem ends “left out”): fix those with write_video_document (draft_id + fix) unless losing it is fine. " : "\n")
                  + (all - lost - empty.size() > 0 ? (all - lost - empty.size()) + " issue(s) have a default fix that create_video applies; they don't block creating." : "");
        // (2026-12-12) the default fix for a picture the
        // video and project don't have adds a card with no picture: the scene is then made without it
        if (!empty.isEmpty()) note += "\n" + empty.size() + " picture(s) a scene names aren't the video's or project's (" + String.join(", ", empty)
                + "): the default adds an EMPTY card (no picture), so the scene would be made without it. Before creating, fix the draft (write_video_document draft_id + fix): "
                + "use a card the project has, a Catalog picture id (search_catalog by name and tags), or a card with Generate settings. After creating, video_warnings shows what's still missing.";
        return part(json(o), Map.of()) + note;
    }

    /** The names of pictures an import would add as cards with no picture ("“X” isn't one of this video's or project's images", left at add). */
    public static List<String> emptyCards(Map<String, Object> body) {
        List<String> out = new ArrayList<>();
        for (Map<String, Object> i : Util.maps(body.get(Keys.ISSUES))) {
            String pr = Util.str(i, Keys.PROBLEM);
            if (!pr.contains("isn't one of this video's or project's images") || !"add".equals(Util.str(i, ImportKeys.CHOSEN).isBlank() ? "add" : Util.str(i, ImportKeys.CHOSEN))) continue;
            int a = pr.indexOf('“'), b = pr.indexOf('”');
            out.add(a >= 0 && b > a ? pr.substring(a + 1, b) : Util.str(i, Keys.ID));
        }
        return out;
    }

    /** issue id → choice, from a tool's choices_json (empty when missing or unreadable). */
    public static Map<String, Object> choices(Map<String, Object> a) {
        String c = Util.str(a, AutopilotKeys.CHOICES_JSON);
        if (c.isBlank()) return new LinkedHashMap<>();
        try { return Util.map(Json.parse(c)); } catch (RuntimeException e) { return new LinkedHashMap<>(); }
    }

    /** The dialogue deliveries a scene's or line's emotion can name: the project's own versions first, each with how it is said. */
    private static String deliveries(Map<String, Object> st, String pid) {
        Map<String, Object> all = new LinkedHashMap<>(Util.map(st.get(Keys.VOICE_EMOTIONS))), own = new LinkedHashMap<>();
        for (Map<String, Object> p : Util.maps(st.get(Keys.PROJECTS))) if (Util.str(p, Keys.ID).equals(pid)) own = Util.map(p.get(Keys.EMOTIONS));
        StringBuilder b = new StringBuilder("\n## Dialogue deliveries (a scene's or a line's emotion: how it is said)\n");
        List<String> names = new ArrayList<>(own.keySet());
        for (String n : all.keySet()) if (!names.contains(n)) names.add(n);
        for (String n : names) {
            String here = Util.str(Util.map(own.get(n)), Keys.DESCRIPTION), words = here.isEmpty() ? Util.str(Util.map(all.get(n)), Keys.DESCRIPTION) : here;
            b.append("- ").append(n).append(own.containsKey(n) ? " (this project's own version)" : "").append(words.isEmpty() ? "" : ": " + Util.cut(words, 110)).append("\n");
        }
        return b.toString();
    }
}
