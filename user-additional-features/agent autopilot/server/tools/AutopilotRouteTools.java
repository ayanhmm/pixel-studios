package pixelstudios.addons.autopilot.tools;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.tools.AutopilotTools.Out;
import pixelstudios.addons.autopilot.tools.AutopilotTools.RouteTool;
import static pixelstudios.addons.autopilot.tools.AutopilotTools.*;
import pixelstudios.util.Keys;
import pixelstudios.catalog.DrawingCheck;
import pixelstudios.catalog.Images;
import pixelstudios.store.dao.UserData;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.web.RequestExecutor;
import pixelstudios.store.Store;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Auto-pilot: tools that are one studio route: the route is called as the page calls it; new Catalog items must come with their details. */
public final class AutopilotRouteTools {
    private AutopilotRouteTools() {}

    /** The tools that add a new picture to Catalog → Images. */
    static final List<String> NEW_ITEM = List.of("draw_picture", "compose_from_shapes");
    /** …by a page job: 3D things (their tags must include 3d), and pictures drawn of a world or a cover. */
    static final List<String> NEW_3D = List.of("save_3d_character", "make_3d_prop", "make_3d_words", "make_blocky_prop", "make_blocky_character"), NEW_VIEW = List.of("make_blocky_world", "make_3d_world", "make_3d_scene", "make_cover");
    static final List<String> KINDS = List.of("character", "place", "thing");

    /**
     * (2026-12-09, owner: whatever Catalog items Auto-pilot makes must have proper tags, description and the other fields)
     * a new Catalog picture is refused until it has a description (what it shows, 20–2,000 characters) and tags (2–12, each
     * at most 30; character, place or thing first, then what it is, e.g. animal, jointed, 3d), plus optional aliases.
     * Null when fine (or not a new picture).
     */
    public static String detailsProblem(String tool, Map<String, Object> a) {
        if ((!NEW_ITEM.contains(tool) && !NEW_3D.contains(tool) && !NEW_VIEW.contains(tool)) || !Util.str(a, Keys.IMAGE_ID).isBlank()) return null;
        String d = Util.str(a, Keys.DESCRIPTION).strip();
        if (d.length() < 20 || d.length() > 2000) return "Nothing saved: give it a description (20–2,000 characters: what it shows, its look, who or what it is, how it is meant to be used) so the owner and later chats can find and judge it.";
        List<String> tags = new ArrayList<>();
        for (Object o : Util.list(a.get(Keys.TAGS))) tags.add(String.valueOf(o).strip().toLowerCase(java.util.Locale.ROOT));
        if (tags.size() < 2 || tags.size() > 12 || tags.stream().anyMatch(t -> t.isBlank() || t.length() > 30))
            return "Nothing saved: give 2–12 tags (each at most 30 characters): character, place or thing first, then what it is (boy, grandmother, fox, village, jointed, 3d…).";
        if (!tool.equals("make_cover") && !KINDS.contains(tags.get(0))) return "Nothing saved: the first tag must be character, place or thing (what kind of picture it is); then what it is.";
        if (tags.stream().anyMatch(t -> List.of("wikimedia commons", "commons", "openverse", "nasa library", "ai", "ai generated", "auto-pilot", "autopilot").contains(t)))
            return "Nothing saved: where it came from is its source, not a tag; leave it out of the tags (the studio sets the source).";
        if (NEW_3D.contains(tool) && !tags.contains("3d")) return "Nothing saved: a 3D object's tags must include 3d.";
        return null;
    }

    /** The tools whose svg becomes a picture's drawing, and what a drawn character needs to act. */
    static final List<String> DRAWS = List.of("draw_picture", "change_drawing", "add_variant", "change_variant"), CHARACTER_PARTS = List.of("head", "mouth-closed", "mouth-open");

    /**
     * (2026-12-24, found in the owner's Eklavya videos: the guru was drawn with cls-4="#1a1a1a" for fill, saved as a jointed
     * character, and stood in every scene as a solid black blob) a drawing is read before it is saved: one that isn't valid
     * SVG or comes out black, and a character with no head or mouths to move, is refused with what to change. Null when fine.
     */
    public static String drawingProblem(String tool, Map<String, Object> a) {
        String svg = Util.str(a, Keys.SVG).isBlank() ? Util.str(Util.map(a.get(AutopilotKeys.FIELDS)), Keys.SVG) : Util.str(a, Keys.SVG);
        if (!DRAWS.contains(tool) || svg.isBlank()) return null;
        String bad = DrawingCheck.problem(DrawingCheck.of(svg));
        if (!bad.isEmpty()) return "Nothing saved: " + bad + ". Send the whole drawing again with that put right.";
        List<String> tags = new ArrayList<>();
        for (Object o : Util.list(a.get(Keys.TAGS))) tags.add(String.valueOf(o).strip().toLowerCase(java.util.Locale.ROOT));
        if (!tool.equals("draw_picture") || !(tags.contains("jointed") || tags.contains("rigged"))) return null;
        List<String> parts = Images.rigParts(svg), miss = new ArrayList<>();
        if (parts.isEmpty()) return "Nothing saved: it's tagged " + (tags.contains("jointed") ? "jointed" : "rigged") + " but has no movable parts (groups with ids such as ps-head, ps-arm-l, ps-mouth-open), so it would stand still in every scene. Draw its parts, or build it with compose_from_shapes; a picture that isn't meant to move goes without that tag.";
        if (tags.contains("character")) for (String p : CHARACTER_PARTS) if (!parts.contains(p)) miss.add("ps-" + p);
        return miss.isEmpty() || tags.contains("animal") || tags.contains("bird") ? null : "Nothing saved: this character has no " + String.join(", ", miss) + ", so it can't talk or nod. Add those groups (compose_from_shapes builds them for you), then save it.";
    }

    /** After a new picture is saved: its description, source (Auto-pilot) and aliases are set, and checked. */
    static Out saveDetails(Out out, Map<String, Object> a) throws IOException {
        String id = Util.str(out.made(), Keys.ID);
        if (id.isBlank()) return out;
        Map<String, Object> body = Util.obj(Keys.DESCRIPTION, Util.str(a, Keys.DESCRIPTION).strip(), Keys.SOURCE, "Auto-pilot");
        if (a.get(Keys.ALIASES) != null) body.put(Keys.ALIASES, a.get(Keys.ALIASES));
        Response r = api("POST", body, "images", id);
        String note = r.status() == 200 ? "" : " Its description could not be saved (" + bad(r) + "): add it with change_picture.";
        List<String> tags = new ArrayList<>();
        synchronized (Store.LOCK) { Map<String, Object> im = Store.IMAGES.get(id); if (im != null) for (Object t : Util.list(im.get(Keys.TAGS))) tags.add(String.valueOf(t)); }
        return new Out(out.text() + note + " Saved with description and tags [" + String.join(", ", tags) + "].", out.error(), out.made(), out.pageJob());
    }

    public static Out route(RouteTool r, Map<String, Object> a) throws IOException {
        if (r.method().equals("SVG")) return drawingText(Util.str(a, Keys.IMAGE_ID), Util.str(a, Keys.VARIANT), a);
        // (2026-12-09, found testing: a model sent compose_from_shapes' pieces as a JSON string, twice) a list or object
        // argument given as JSON text is read as that list or object
        Map<String, Object> props = Util.map(r.tool().schema().get(AutopilotKeys.PROPERTIES));
        for (var e : new ArrayList<>(a.entrySet())) {
            String type = Util.str(Util.map(props.get(e.getKey())), Keys.TYPE);
            if ((type.equals("array") || type.equals("object")) && e.getValue() instanceof String txt && txt.strip().matches("(?s)[\\[{].*[\\]}]"))
                try { a.put(e.getKey(), Json.parse(txt.strip())); } catch (RuntimeException bad) { /* left as it was: the studio says what's wrong */ }
        }
        String path = r.path(), q = "";
        int qi = path.indexOf('?');
        if (qi >= 0) { q = path.substring(qi + 1); path = path.substring(0, qi); }
        java.util.Set<String> used = new java.util.HashSet<>(List.of("fields", "part", NEW_ANYWAY));   // (new_anyway is Auto-pilot's own, not the studio's)
        List<String> parts = new ArrayList<>();
        for (String seg : path.split("/")) {
            if (seg.startsWith("{") && seg.endsWith("}")) {
                String k = seg.substring(1, seg.length() - 1), v = Util.str(a, k).strip();
                if (!v.matches("[A-Za-z0-9][A-Za-z0-9_.:\\-]{0,99}")) return Out.err(k + " must be an id (letters, digits, - _ . :), not “" + Util.cut(v, 40) + "”.");
                parts.add(v); used.add(k);
            } else parts.add(seg);
        }
        Map<String, String> query = new LinkedHashMap<>();
        String fileOf = "";   // "@k": the Catalog picture named by argument k is sent as the uploaded file (as the page sends one)
        if (!q.isEmpty()) for (String k : q.split(",")) {
            if (k.startsWith("@")) { used.add(k.substring(1)); fileOf = Util.str(a, k.substring(1)); continue; }
            used.add(k); if (a.containsKey(k) && !Util.str(a, k).isBlank()) query.put(k, Util.str(a, k));
        }
        Map<String, Object> body = new LinkedHashMap<>(Util.map(a.get(AutopilotKeys.FIELDS)));
        for (Map.Entry<String, Object> e : a.entrySet()) if (!used.contains(e.getKey())) body.put(e.getKey(), e.getValue());
        // (2026-12-15) an edit of a video: its warnings come back after it (only the scenes it changed, and the whole video's)
        String wRid = AutopilotWarnings.editedVideo(r.method(), parts);
        List<Map<String, Object>> wBefore = wRid == null ? List.of() : AutopilotWarnings.fetch(wRid);
        Set<String> wNamed = parts.size() >= 4 && parts.get(2).equals("clips") ? Set.of(parts.get(3)) : Set.of();
        Response res;
        if (!fileOf.isBlank()) {
            Path src;
            synchronized (Store.LOCK) {
                Map<String, Object> im = Store.IMAGES.get(fileOf);
                if (im == null) return Out.err("No Catalog picture " + Util.cut(fileOf, 40) + ".");
                src = UserData.root().resolve(Util.str(im, Keys.FILE)).normalize();
            }
            // (review 2026-12-23) the real path too: normalize() only tidies the text, so a link inside user-data/
            // pointing anywhere on the Mac used to read as being inside it (the same check as web/FileServing).
            if (!Util.inside(src, UserData.root()) || !Files.isRegularFile(src)) return Out.err("That picture's file is missing.");
            Path tmp = Files.createTempFile("ap-upload-", ".part");
            try {
                Files.copy(src, tmp, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                res = RequestExecutor.call(new Request(r.method(), parts, body, new byte[0], tmp, src.getFileName().toString(), query, false));
            } finally { Files.deleteIfExists(tmp); }
        } else res = api(r.method(), r.method().equals("GET") ? null : body, query, parts.toArray(String[]::new));
        if (res.status() != 200) return Out.err(bad(res));
        Map<String, Object> made = null;
        if (r.made() != null) {
            Map<String, Object> b = Util.map(res.body());
            String id = Util.str(b, Keys.ID);
            for (String k : List.of("image", "template", "block", "movement", "aspect", "watermark", "audio", "idea", "workflow", "reel", "project", "save", "card"))
                if (id.isBlank() && b.get(k) instanceof Map<?, ?> m) id = Util.str(Util.map(m), Keys.ID);
            if (id.isBlank()) for (String k : List.of("image_id", "template_id", "id", "video_id", "project_id")) if (!Util.str(a, k).isBlank()) { id = Util.str(a, k); break; }
            String nm = Util.str(b, Keys.NAME).isBlank() ? (Util.str(b, Keys.TITLE).isBlank() ? Util.str(a, Keys.NAME) : Util.str(b, Keys.TITLE)) : Util.str(b, Keys.NAME);
            made = Util.clean(Util.obj(Keys.KIND, r.made(), Keys.ID, id, Keys.NAME, nm, Keys.ACTION, r.method().equals("DELETE") ? "deleted" : "changed"));
        }
        return new Out(part(json(res.body()), a) + after(r, Util.map(res.body())) + (wRid == null ? "" : AutopilotWarnings.note(wRid, wBefore, wNamed))
                + (r.tool().name().equals("video_warnings") ? AutopilotWarnings.all(AutopilotStillScenes.warnings(Util.str(a, Keys.VIDEO_ID))) : ""), false, made, null);
    }

    /**
     * (2026-12-09, found testing: asked for a jointed fox chef twice, the model drew it without forearms both times and never
     * read the owner's guide that gives the joints, nesting and pivots) drawing a character or an animal needs that guide read
     * in this chat first: the owner's guides in "Characters & rigs" (a character) or "Animals & things" (an animal or bird).
     */
    static String guideFirst(AutopilotContext ctx, RouteTool r, Map<String, Object> a) {
        if (!List.of("draw_picture", "compose_from_shapes").contains(r.tool().name())) return null;
        // (2026-12-09, found testing: "Raju 2" was saved as a new picture four times while being fixed) one name, one picture
        String want = Util.str(a, Keys.IMAGE_ID).isBlank() ? Util.str(a, Keys.NAME).strip() : "";   // redoing a picture keeps its name
        synchronized (Store.LOCK) {
            for (Map<String, Object> x : Store.IMAGES.values()) if (!want.isEmpty() && Util.str(x, Keys.NAME).equalsIgnoreCase(want))
                return "Nothing saved: a picture called “" + Util.str(x, Keys.NAME) + "” is already in the Catalog (" + Util.str(x, Keys.ID) + "). To fix or redo it, use change_drawing (or compose_from_shapes with image_id) on " + Util.str(x, Keys.ID) + "; for a different picture, give it a name of its own.";
        }
        String similar = similarFirst(a);
        if (similar != null) return similar;
        if (ctx == null || !r.tool().name().equals("draw_picture")) return null;
        List<String> tags = new ArrayList<>();
        for (Object o : Util.list(a.get(Keys.TAGS))) tags.add(String.valueOf(o).toLowerCase(java.util.Locale.ROOT));
        String group = tags.contains("animal") || tags.contains("bird") ? "Animals & things" : tags.contains("character") ? "Characters & rigs" : null;
        if (group == null) return null;
        List<String> ids = new ArrayList<>(), lines = new ArrayList<>();
        try {
            for (Map<String, Object> g : Util.maps(Util.map(api("GET", null, "guides").body()).get(Keys.GUIDES)))
                if (Util.str(g, Keys.GROUP).equals(group) && Util.str(g, Keys.WHEN).toLowerCase(java.util.Locale.ROOT).contains("draw")) { ids.add(Util.str(g, Keys.ID)); lines.add(Util.str(g, Keys.ID) + " “" + Util.str(g, Keys.TITLE) + "”"); }
        } catch (IOException e) { return null; }
        if (ids.isEmpty()) return null;
        for (Map<String, Object> m : Util.maps(ctx.c.get(AutopilotKeys.MESSAGES)))
            for (Map<String, Object> k : Util.maps(m.get(AutopilotKeys.CALLS))) if (Util.str(k, Keys.NAME).equals("read_guide") && ids.contains(Util.str(Util.map(k.get(AutopilotKeys.ARGS)), Keys.NAME).isBlank() ? Util.str(Util.map(k.get(AutopilotKeys.ARGS)), Keys.ID) : Util.str(Util.map(k.get(AutopilotKeys.ARGS)), Keys.NAME))) return null;
        return "Nothing saved yet. Before drawing " + (group.startsWith("Animals") ? "an animal" : "a character") + ", read the owner's guide for it with read_guide: " + String.join(", ", lines)
                + ". It gives the joints, how the parts nest and where each pivot goes; then draw it that way. Or, often better looking: put it together from the drawing desk's ready-made pieces (drawing_shapes, then compose_from_shapes), already on the rig.";
    }

    static final String NEW_ANYWAY = "new_anyway";

    /**
     * (2026-12-12) a new picture whose name matches pictures already in the Catalog (the same kind: character, place or thing)
     * isn't saved until the model has looked at them: it reuses one, makes a variant of one, or passes new_anyway: true when
     * none fits. Redoing a picture (image_id) isn't checked. (review 2026-12-15 #5) It matches on the words that say what the
     * thing is, colours, sizes and ages left out, and more than half of them must be in the other picture's name or aliases:
     * "Old man" isn't "Old tree", "Red lantern" isn't "Red car", but "Brown horse" is "White horse".
     */
    static String similarFirst(Map<String, Object> a) {
        if (Util.truthy(a, NEW_ANYWAY) || !Util.str(a, Keys.IMAGE_ID).isBlank()) return null;
        List<String> words = new ArrayList<>();   // words of three letters or more ("AP sun" isn't "AP moon")
        for (String w : AutopilotCatalogMatch.keyWords(Util.str(a, Keys.NAME))) if (w.length() >= 3) words.add(w);
        if (words.isEmpty()) return null;
        List<List<String>> asked = new ArrayList<>(List.of(words));
        for (Object al : Util.list(a.get(Keys.ALIASES))) {
            List<String> aw = new ArrayList<>();
            for (String w : AutopilotCatalogMatch.keyWords(String.valueOf(al))) if (w.length() >= 3) aw.add(w);
            if (!aw.isEmpty()) asked.add(aw);
        }
        String kind = "";
        for (Object t : Util.list(a.get(Keys.TAGS))) { String k = String.valueOf(t).toLowerCase(java.util.Locale.ROOT); if (List.of("character", "place", "thing").contains(k)) { kind = k; break; } }
        if (kind.isEmpty() && Util.str(a, Keys.KIND).equals("character")) kind = "character";
        List<Map<String, Object>> hits = new ArrayList<>();
        synchronized (Store.LOCK) {
            for (Map<String, Object> x : Store.IMAGES.values()) {
                if (Util.truthy(x, Keys.HIDDEN) || !kind.isEmpty() && !AutopilotCatalogMatch.hasTag(x, kind)) continue;
                java.util.Set<String> own = new java.util.HashSet<>(AutopilotCatalogMatch.words(Util.str(x, Keys.NAME)));
                for (Object al : Util.list(x.get(Keys.ALIASES))) own.addAll(AutopilotCatalogMatch.words(String.valueOf(al)));
                if (asked.stream().anyMatch(ws -> alike(ws, own))) hits.add(x);
            }
        }
        if (hits.isEmpty()) return null;
        hits.sort((p, q) -> AutopilotCatalogMatch.score(q, words) - AutopilotCatalogMatch.score(p, words));
        List<String> lines = new ArrayList<>();
        for (Map<String, Object> x : hits.subList(0, Math.min(6, hits.size()))) {
            List<String> vs = new ArrayList<>();
            for (Map<String, Object> v : Util.maps(x.get(Keys.VARIANTS))) vs.add(Util.str(v, Keys.NAME));
            lines.add(Util.str(x, Keys.ID) + " “" + Util.str(x, Keys.NAME) + "”" + (Util.list(x.get(Keys.TAGS)).isEmpty() ? "" : " tags " + Util.list(x.get(Keys.TAGS))) + (vs.isEmpty() ? "" : " variants " + vs));
        }
        return "Nothing saved yet: the Catalog already has " + (kind.isEmpty() ? "pictures" : kind + "s") + " with this name: " + String.join("; ", lines)
                + ". Look at the closest (look_at_picture) and reuse it, or add a variant to it (add_variant) for another look. Only if none of them is what's wanted, call this again with new_anyway: true.";
    }

    /** More than half of the asked words are in the other picture's words (one word: that word). */
    public static boolean alike(List<String> asked, java.util.Set<String> own) {
        long n = asked.stream().filter(own::contains).count();
        return n * 2 > asked.size();
    }

    /** (2026-12-09, found testing: new characters were drawn from nothing and looked like mannequins) a drawing's SVG text, to start from. */
    static Out drawingText(String id, String variant, Map<String, Object> a) throws IOException {
        if (!id.matches("[A-Za-z0-9][A-Za-z0-9_.:\\-]{0,99}")) return Out.err("image_id must be an id.");
        String file, name;
        synchronized (Store.LOCK) {
            Map<String, Object> im = Store.IMAGES.get(id);
            if (im == null) return Out.err("No picture " + id + ". search_catalog finds them.");
            file = Util.str(im, Keys.FILE); name = Util.str(im, Keys.NAME);
            if (!variant.isBlank()) {
                Map<String, Object> v = null;
                for (Map<String, Object> x : Util.maps(im.get(Keys.VARIANTS))) if (Util.str(x, Keys.ID).equals(variant) || Util.str(x, Keys.NAME).equalsIgnoreCase(variant)) v = x;
                if (v == null) return Out.err("“" + name + "” has no variant " + variant + ".");
                file = Util.str(v, Keys.FILE);
            }
        }
        if (!file.toLowerCase(java.util.Locale.ROOT).endsWith(".svg")) return Out.err("“" + name + "” isn't an SVG drawing.");
        Path f = UserData.root().resolve(file).normalize();
        if (!Util.inside(f, UserData.root()) || !Files.isRegularFile(f)) return Out.err("Its file is missing.");
        return Out.ok(part(Files.readString(f), a));
    }

    /** (2026-12-09, found testing: drawings were never checked, and parts were missing) what to do next, after a drawing. */
    static String after(RouteTool r, Map<String, Object> b) {
        String n = r.tool().name();
        String warn = n.endsWith("_variant") && !Util.str(b, Keys.WARNING).isBlank() ? "\n\nWarning (saved all the same): " + Util.str(b, Keys.WARNING) : "";   // (2026-12-29) parts this look lacks
        if (!List.of("draw_picture", "change_drawing", "add_variant", "change_variant", "compose_from_shapes").contains(n)) return warn;
        List<Object> rig = Util.list(b.get(Keys.RIG));
        StringBuilder t = new StringBuilder(warn + "\n\n");
        if (!rig.isEmpty()) {
            List<String> missing = new ArrayList<>();
            boolean animal = Util.list(b.get(Keys.TAGS)).stream().anyMatch(x -> List.of("animal", "bird").contains(String.valueOf(x)));
            for (String want : List.of("head", "arm-l", "arm-r", "forearm-l", "forearm-r", "leg-l", "leg-r", "shin-l", "shin-r"))
                if (!rig.contains(want) && !animal) missing.add(want);
            // (found testing) the desk names them eyes / eye-l + eye-r, and mouth-closed + mouth-open (talking needs the open one)
            if (!animal && !rig.contains("eyes") && !(rig.contains("eye-l") && rig.contains("eye-r"))) missing.add("eyes (blinking)");
            if (!animal && !rig.contains("mouth-open") && !rig.contains("mouth")) missing.add("mouth-open (talking)");
            t.append("Movable parts found: ").append(rig).append(". ");
            if (!missing.isEmpty() && rig.contains("head")) t.append("A jointed character usually also has: ").append(missing).append(" (see the guide on jointed characters). ");
            if (rig.contains("arm-l") && rig.contains("leg-l") && !animal)
                t.append("Joints to check against (the house rig, viewBox 0 0 200 400): neck 100 146, shoulders 54.5 / 145.5 162, elbows y 210, hips 89 / 111 252, knees y 316, soles y 380; the head, ears, hair and each limb's top must overlap the body, never float apart. ");
        } else if (n.equals("draw_picture") || n.equals("compose_from_shapes") && Util.list(b.get(Keys.TAGS)).contains("character")) t.append("It has no movable parts (no ps-… groups): fine for a place or a still thing, not for a character that moves. ");
        t.append("Now look at it with look_at_picture").append(n.contains("variant") ? " (with its variant)" : "")
         .append(": ask how it looks against the brief (face, hair, clothes and colours, proportions, the prop, anything floating or missing), not about ids, which a picture doesn't show. Fix what it finds with ")
         .append(n.contains("variant") ? "change_variant" : "change_drawing").append(", changing only the pieces that are wrong (don't redraw it all), and look again until it matches.");
        return t.toString();
    }

}
