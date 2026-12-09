package pixelstudios;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The owner's own media in Connections, and what's added to a finished video after the clips are joined.
 *
 * <ul>
 *   <li><b>Audio</b> (Catalog → Audios): music and voiceovers, user-data/media/audio/&lt;id&gt;.json with the file in
 *       user-data/media/audio/files/. A video may get audio tracks at Build: {@code reel.audio = {clip_volume, tracks: [{id,
 *       volume, start, offset, loop}]}} (volumes in %, start = when it comes in, offset = where in the track it starts).</li>
 *   <li><b>Images</b> (Catalog → Images): pictures uploaded, or thumbnails kept for later, user-data/media/image-library/&lt;id&gt;.json
 *       with the picture in images/library/. Thumbnails can be made from them.</li>
 *   <li><b>Captioned version</b>: the finished video sent to a caption site and brought back with burned-in captions,
 *       {@code reel.captioned = {file, site, status: waiting | ready, use, stale, from}} (from: the Final video it was made from, "final|final_built", 2026-12-08). When it's ready and current, it's what's posted.</li>
 * </ul>
 */
final class Library {
    private Library() {}

    static final Set<String> AUDIO_EXT = Set.of(".mp3", ".m4a", ".wav", ".aac", ".ogg", ".flac");

    static Path audioDir() { return Layout.dir("audio"); }
    static Path imageDir() { return Layout.dir("image-library"); }

    static List<Object> list(Map<String, Map<String, Object>> m) {
        List<Object> out = new ArrayList<>(m.values());
        out.sort((a, b) -> U.str(U.map(b), "created").compareTo(U.str(U.map(a), "created")));   // newest first
        return out;
    }

    static Map<String, Object> audioOut(Map<String, Object> a) {
        Map<String, Object> o = new java.util.LinkedHashMap<>(a);
        o.put("url", "user-data/" + U.str(a, "file"));
        return o;
    }

    static Map<String, Object> imageOut(Map<String, Object> a) {
        Map<String, Object> o = new java.util.LinkedHashMap<>(a);
        o.put("url", "user-data/" + U.str(a, "file"));
        o.put("kind", !U.str(a, "lottie").isEmpty() ? "lottie" : U.str(a, "file").toLowerCase(Locale.ROOT).endsWith(".svg") ? "svg" : "picture");   // an animation (its picture is its still), drawn in code, or a picture
        if (!U.str(a, "lottie").isEmpty()) o.put("lottie_url", "user-data/" + U.str(a, "lottie"));
        if (!o.containsKey("tags")) o.put("tags", List.of());
        if (!Variants.list(a).isEmpty()) o.put("variants", Variants.out(a));   // (2026-12-03) its other versions, each with its url
        return o;
    }

    static double r4(double v) { return Math.round(v * 10000) / 10000.0; }

    // ------------------------------------------------------------ rigged pictures (2026-11-30)
    /** When a picture is added: an SVG drawing with named parts (ps-head, ps-arm-l…) is rigged, and tagged "rigged", so
     *  a filter or an agent finds it. (A tag added by hand later is checked in POST /images/<id>.) True when it changed. */
    static boolean syncRig(Map<String, Object> e) {
        boolean changed = false;
        if (U.str(e, "file").toLowerCase(Locale.ROOT).endsWith(".svg") && U.str(e, "lottie").isEmpty()) {
            List<String> rig;
            try { rig = Images.rigParts(Files.readString(Config.UD.resolve(U.str(e, "file")))); } catch (IOException | RuntimeException x) { rig = null; }
            if (rig != null) {
                if (rig.isEmpty() && e.containsKey("rig")) { e.remove("rig"); changed = true; }
                else if (!rig.isEmpty() && !rig.equals(U.list(e.get("rig")))) { e.put("rig", new ArrayList<Object>(rig)); changed = true; }
            }
        }
        List<Object> tags = new ArrayList<>(U.list(e.get("tags")));
        boolean rigged = !U.list(e.get("rig")).isEmpty(), has = tags.contains("rigged");
        if (rigged && !has && tags.size() < 12) { tags.add("rigged"); e.put("tags", tags); changed = true; }
        if (!rigged && has) { tags.remove("rigged"); e.put("tags", tags); changed = true; }
        return changed;
    }


    /** What a rigged picture does in scenes, as the owner set it (✎ Edit → Movements): {moves: {<action>: {on?, speed?,
     *  amount?, part?, note?}}, custom: [{name, part, kind, amount?, speed?, note?}]}. Built-in actions: talk, blink,
     *  nod, wave, walk, idle (a part's own loop: tail, wings…). A custom move loops a part all through the scene. */

    /** Can it be cropped to {x, y, w, h} (parts of 1)? Pictures in Catalog → Images only, see-through SVG or PNG,
     *  not rigged (its parts' pivots would move), not a place or background (they fill the frame). */
    static String cropError(Map<String, Object> e, Map<String, Object> body) {
        double x = U.num(body, "x"), y = U.num(body, "y"), w = U.num(body, "w"), h = U.num(body, "h");
        if (!(body.get("w") instanceof Number) || !(body.get("h") instanceof Number) || x < 0 || y < 0 || w < 0.02 || h < 0.02 || x + w > 1.0001 || y + h > 1.0001) return "the box is {x, y, w, h} in parts of the picture";
        String file = U.str(e, "file").toLowerCase(Locale.ROOT);
        if (!file.startsWith("media/images/library/")) return "only pictures in Catalog → Images are cropped";
        if (!U.str(e, "lottie").isEmpty() || !(file.endsWith(".svg") || file.endsWith(".png"))) return "only SVG and PNG pictures are cropped";
        if (!U.list(e.get("rig")).isEmpty()) return "rigged pictures aren't cropped (their parts turn about fixed points): they're measured instead";
        for (Object t : U.list(e.get("tags"))) if (List.of("place", "background").contains(String.valueOf(t))) return "places and backgrounds aren't cropped";
        for (Object t : U.list(e.get("tags"))) if (String.valueOf(t).equals("component")) return "components aren't cropped (they're drawn where they sit on a character: clothes, a hat, a beard)";
        if (Boolean.FALSE.equals(e.get("transparent"))) return "it has a background, so it isn't cropped";
        return null;
    }

    /** Why these Movements can't be a picture's of this type (Movements.pictureType), or null. */
    static String movesError(Object v, String pictureType) {
        String bad = movesError(v);
        if (bad != null || v == null) return bad;
        Map<String, Object> m = U.map(v);
        if (m.get("pose") != null) { String badP = Poses.pickError(m.get("pose"), pictureType); if (badP != null) return "moves.pose: " + badP + "."; }   // (2026-12-09) a pose from Catalog → Templates → Poses
        if (U.map(m.get("moves")).isEmpty() && U.list(m.get("custom")).isEmpty()) return null;
        if (pictureType.isEmpty()) return "This picture isn't rigged (it has no named parts), so it does no movements.";
        for (Object o : U.list(m.get("custom"))) {
            Map<String, Object> c = U.map(o), mv = c.containsKey("movement") ? Movements.get(U.str(c, "movement")) : null;
            String noTip = Movements.typeTurnError(c.get("steps"), pictureType);   // (2026-12-09) a drawn picture's own steps can't tip forward
            if (noTip != null) return noTip + ".";
            if (mv == null) continue;
            String wrong = Movements.typeError(mv, pictureType);
            if (wrong != null) return wrong + ".";
        }
        for (Object a : U.map(m.get("moves")).values()) { String noTip = Movements.typeTurnError(U.map(a).get("steps"), pictureType); if (noTip != null) return noTip + "."; }
        return null;
    }

    static String movesError(Object v) {
        if (v == null) return null;
        if (!(v instanceof Map)) return "moves must be {moves: {action: {…}}, custom: [...]}";
        Map<String, Object> m = U.map(v);
        for (String k : m.keySet()) if (!List.of("moves", "custom", "pose").contains(k)) return "moves: unknown part '" + k + "' (moves, custom, pose)";
        for (var e : U.map(m.get("moves")).entrySet()) {
            if (!Movements.ACTIONS.contains(e.getKey())) return "moves: '" + e.getKey() + "' isn't one of " + Movements.ACTIONS;
            String bad = moveError(U.map(e.getValue()), false);
            if (bad != null) return "moves." + e.getKey() + ": " + bad;
            if (U.map(e.getValue()).get("steps") != null) { String badS = Movements.stepsError(U.map(e.getValue()).get("steps")); if (badS != null) return "moves." + e.getKey() + " (its own way): " + badS; }
        }
        if (m.get("custom") != null && !(m.get("custom") instanceof List)) return "moves.custom must be a list";
        if (U.list(m.get("custom")).size() > 60) return "at most 60 moves of your own (a scene's elements' and its timeline's included)";
        for (Object o : U.list(m.get("custom"))) {
            Map<String, Object> c = U.map(o);
            if (c.containsKey("movement")) {   // one of Catalog → Templates → Movements
                Map<String, Object> mv = Movements.get(U.str(c, "movement"));
                if (mv == null) return "there's no movement '" + U.str(c, "movement") + "' in Catalog → Templates → Movements";
                if (U.truthy(mv, "action")) return "“" + U.str(mv, "name") + "” is one of the built-in actions: set it in moves." + U.str(mv, "action");
                if (c.get("steps") != null) { String badS = Movements.stepsError(c.get("steps")); if (badS != null) return U.str(mv, "name") + " (its own way): " + badS; }
                String bad = moveError(c, true);
                if (bad != null) return U.str(mv, "name") + ": " + bad;
                continue;
            }
            if (U.str(c, "name").isBlank() || U.str(c, "name").length() > 40) return "each move of your own needs a name of at most 40 characters (or a movement from the catalog)";
            if (!Movements.KINDS.contains(U.str(c, "kind"))) return "a move's kind is one of " + Movements.KINDS;
            if (!U.str(c, "part").matches(Movements.PART_RE)) return "a move names one of the drawing's parts (e.g. tail, arm-l)";
            String bad = moveError(c, true);
            if (bad != null) return U.str(c, "name") + ": " + bad;
        }
        return null;
    }
    /** A movement's sounds (2026-12-01): [{audio, when: start | each | end, every?: 1–20, offset?: -5–30 s, volume?: 0–300}], at most 4. */
    static String moveSfxError(Object v) {
        if (v == null) return null;
        if (!(v instanceof List) || U.list(v).size() > 4) return "sfx is a list of at most 4 sounds {audio, when, every?, offset?, volume?}";
        for (Object o : U.list(v)) {
            if (!(o instanceof Map)) return "each sound is {audio, when, every?, offset?, volume?}";
            Map<String, Object> x = U.map(o);
            for (String k : x.keySet()) if (!List.of("audio", "when", "every", "offset", "volume").contains(k)) return "a sound has audio, when, every, offset and volume";
            if (!Store.AUDIO.containsKey(U.str(x, "audio"))) return "no sound '" + U.str(x, "audio") + "' in Catalog → Audios";
            if (!List.of("start", "each", "end").contains(U.str(x, "when"))) return "a sound's when is start, each (each time it repeats) or end";
            for (String k : List.of("every", "offset", "volume")) if (x.get(k) != null && !(x.get(k) instanceof Number)) return k + " must be a number";
            if (x.get("every") != null && (U.num(x, "every") < 1 || U.num(x, "every") > 20 || U.num(x, "every") != Math.floor(U.num(x, "every")))) return "every is a whole number 1–20";
            if (!Templates.inRange(x.get("offset"), -5, 30) || !Templates.inRange(x.get("volume"), 0, 300)) return "a sound's offset is -5–30 s, its volume 0–300 %";
        }
        return null;
    }
    private static String moveError(Map<String, Object> x, boolean custom) {
        for (String k : x.keySet()) if (!List.of("on", "speed", "amount", "part", "note", "name", "kind", "when", "movement", "steps", "sfx", "once", "element", "from", "to", "after").contains(k)) return "unknown setting '" + k + "'";
        // (2026-12-01) a scene's moving element (its parts are named e1-wing-l…), and the scene timeline: from (s), to (s;
        // none = until the end) or after another timeline entry (its number, from 0)
        if (x.get("element") != null && !U.str(x, "element").matches("e[0-9]{1,2}")) return "element is one of the scene's elements (e1, e2…)";
        if (!custom && (x.get("element") != null || x.get("from") != null || x.get("to") != null || x.get("after") != null)) return "element, from, to and after are for a picture's own moves";
        for (String k : List.of("from", "to")) if (x.get(k) != null && (!(x.get(k) instanceof Number) || U.num(x, k) < 0 || U.num(x, k) > 600)) return k + " is a number of seconds, 0–600";
        if (x.get("to") != null && x.get("from") == null) return "to needs a from";
        if (x.get("to") != null && U.num(x, "to") <= U.num(x, "from")) return "to comes after from";
        if (x.get("after") != null && (!(x.get("after") instanceof Number) || U.num(x, "after") < 0 || U.num(x, "after") > 59 || U.num(x, "after") != Math.floor(U.num(x, "after")))) return "after is the number of another timeline entry (0–59)";
        if (x.get("once") != null && !(x.get("once") instanceof Boolean)) return "once is true or false";
        String badSfx = moveSfxError(x.get("sfx"));
        if (badSfx != null) return badSfx;
        if (x.get("on") != null && !(x.get("on") instanceof Boolean)) return "on is true or false";
        String badSA = Movements.speedAmountError(x, " (1 = as built)");
        if (badSA != null) return badSA;
        if (x.get("part") != null && !U.str(x, "part").matches(Movements.PART_RE)) return "part is one of the drawing's parts";
        if (U.str(x, "note").length() > 300) return "a note is at most 300 characters";
        if (custom && x.get("when") != null && !Movements.WHEN.contains(U.str(x, "when"))) return "when is always, talking or still";
        return null;
    }

    /** The owner's tabs of Catalog → Images, Audios or Videos (beside "All …"): [{id, name, tags?, any?, q?, kind?}], each
     *  a filter on top of all of them. Kept in user-data/media/image-tabs.json, audio-tabs.json and video-tabs.json. */
    static final Map<String, String> TAB_FILES = Map.of("images", "image-tabs.json", "audio", "audio-tabs.json", "videos", "video-tabs.json");
    static final Map<String, List<String>> TAB_KINDS = Map.of("images", List.of("picture", "svg", "lottie"), "audio", List.of("music", "effect", "voice"), "videos", List.of());
    static Path tabsPath(String kind) { return Layout.dir("images").getParent().resolve(TAB_FILES.get(kind)); }
    static List<Object> mediaTabs(String kind) { return U.list(U.map(Store.readJson(tabsPath(kind))).get("tabs")); }
    static String tabsError(Object v, String media) {
        if (!(v instanceof List)) return "tabs must be a list";
        if (U.list(v).size() > 30) return "at most 30 tabs";
        for (Object o : U.list(v)) {
            Map<String, Object> t = U.map(o);
            if (U.str(t, "name").isBlank() || U.str(t, "name").length() > 40) return "each tab needs a name of at most 40 characters";
            for (String k : t.keySet()) if (!List.of("id", "name", "tags", "q", "kind", "any").contains(k)) return "a tab has id, name, tags, q, kind and any";
            if (t.get("tags") != null && (!(t.get("tags") instanceof List) || U.list(t.get("tags")).size() > 12)) return "a tab's tags are a list of at most 12";
            if (U.str(t, "q").length() > 100) return "a tab's search is at most 100 characters";
            if (!U.str(t, "kind").isEmpty() && !TAB_KINDS.get(media).contains(U.str(t, "kind"))) return TAB_KINDS.get(media).isEmpty() ? "a videos tab has no kind" : "a tab's kind is " + String.join(", ", TAB_KINDS.get(media));
        }
        return null;
    }

    // ------------------------------------------------------------ details: description, source, aliases
    /** Aliases as given (a list, or text with commas or new lines): trimmed, no repeats (case ignored), at most 30 of at
     *  most 100 characters; null if bad. An alias is another name to find it by (the search it was saved from). */
    static List<Object> aliases(Object v) {
        List<Object> out = new ArrayList<>();
        if (v == null) return out;
        for (Object o : v instanceof String s ? List.of((Object[]) s.split("[,\\n]")) : U.list(v)) {
            String t = String.valueOf(o).strip().replaceAll("\\s+", " ");
            if (t.isEmpty() || out.stream().anyMatch(x -> String.valueOf(x).equalsIgnoreCase(t))) continue;
            if (t.length() > 100 || out.size() >= 30) return null;
            out.add(t);
        }
        return out;
    }

    /** Why the details in body (description, source, aliases) can't be kept, or null. */
    static String detailsError(Map<String, Object> body) {
        if (body.containsKey("description") && U.str(body, "description").length() > 2000) return "A description is at most 2000 characters.";
        if (body.containsKey("source") && U.str(body, "source").length() > 120) return "source is at most 120 characters.";
        if (body.containsKey("aliases") && aliases(body.get("aliases")) == null) return "At most 30 aliases, each at most 100 characters.";
        return null;
    }

    static void applyDetails(Map<String, Object> e, Map<String, Object> body) {
        if (body.containsKey("description")) { String d = U.str(body, "description").strip(); if (d.isEmpty()) e.remove("description"); else e.put("description", d); }
        if (body.containsKey("source") && !U.str(body, "source").isBlank()) e.put("source", U.str(body, "source").strip());
        if (body.containsKey("aliases")) { List<Object> a = aliases(body.get("aliases")); if (a == null || a.isEmpty()) e.remove("aliases"); else e.put("aliases", a); }
    }

    /** Adds the words it was found with as an alias (saved from a search). Call under the lock; the caller writes it. */
    static boolean addAlias(Map<String, Object> e, String words) {
        String w = words == null ? "" : words.strip().replaceAll("\\s+", " ");
        if (w.isEmpty() || w.length() > 100) return false;
        List<Object> a = new ArrayList<>(U.list(e.get("aliases")));
        if (a.stream().anyMatch(x -> String.valueOf(x).equalsIgnoreCase(w)) || w.equalsIgnoreCase(U.str(e, "name"))) return false;
        if (a.size() >= 30) a.remove(0);
        a.add(w);
        e.put("aliases", a);
        return true;
    }

    /** The tags older saves added for where a file came from (now its source field): taken off, once. */
    static final Map<String, String> SOURCE_TAGS = Map.of("commons", "wikimedia commons", "openverse", "openverse", "lottiefiles", "lottiefiles");

    static void dropSourceTags(Map<String, Map<String, Object>> all, java.util.function.Function<String, Path> path) {
        for (Map<String, Object> e : all.values()) {
            String t = SOURCE_TAGS.get(U.str(e, "source"));
            if (t == null || !U.list(e.get("tags")).contains(t)) continue;
            List<Object> tags = new ArrayList<>(U.list(e.get("tags")));
            tags.remove(t);
            e.put("tags", tags);
            Store.writeJson(path.apply(U.str(e, "id")), e);
        }
    }

    /** A Catalog image's, audio's or video's name: at most this many characters (as when it's added). */
    static final int MAX_NAME = 80;

    /** ✎ Edit of a Catalog image, audio or video: what's wrong with its details, new name or tags, or null. */
    static String editError(Map<String, Object> body) {
        String bad = detailsError(body);
        if (bad != null) return bad;
        if (body.containsKey("name") && U.str(body, "name").strip().length() > MAX_NAME) return "Give it a name of at most " + MAX_NAME + " characters.";
        if (body.containsKey("tags") && tags(body.get("tags")) == null) return TAGS_ERROR;
        if (body.get("drawn_facing") != null && !List.of("left", "right", "").contains(U.str(body, "drawn_facing"))) return "drawn_facing is left or right (which way the picture is drawn looking; \"\" = not said: right)";
        return null;
    }

    /** ✎ Edit of a Catalog image, audio or video (checked with editError first): its details, hidden on/off, a new name when
     *  one is sent and isn't blank, and (withTags) its tags. Nothing is written. */
    static void applyEdit(Map<String, Object> e, Map<String, Object> body, boolean withTags) {
        applyDetails(e, body);
        if (body.containsKey("hidden")) { if (U.truthy(body, "hidden")) e.put("hidden", true); else e.remove("hidden"); }   // left out of lists and pickers
        if (body.containsKey("drawn_facing")) { if (U.truthy(body, "drawn_facing")) e.put("drawn_facing", U.str(body, "drawn_facing")); else e.remove("drawn_facing"); }   // (2026-12-03) which way it's drawn looking
        if (body.containsKey("name") && !U.str(body, "name").isBlank()) e.put("name", U.str(body, "name").strip());
        if (withTags && body.containsKey("tags")) e.put("tags", tags(body.get("tags")));
    }

    /** A Catalog image, audio or video into Recently deleted (to restore or delete for good): off its map, then its files and its .json into the bin. */
    static void toBin(Map<String, Map<String, Object>> map, String kind, Map<String, Object> e, Path json, Path... files) {
        map.remove(U.str(e, "id"));
        List<Path> paths = new ArrayList<>(java.util.Arrays.asList(files));
        paths.add(json);
        Bin.put(kind, U.str(e, "name"), paths, U.obj("id", U.str(e, "id")));
    }

    /** At most this many tags, each at most MAX_TAG_LEN characters; TAGS_ERROR says so. */
    static final int MAX_TAGS = 12, MAX_TAG_LEN = 30;
    static final String TAGS_ERROR = "At most " + MAX_TAGS + " tags, each at most " + MAX_TAG_LEN + " characters.";

    /** Tags as given (a list, or text with commas): lower case, trimmed, at most MAX_TAGS of at most MAX_TAG_LEN characters; null if bad. */
    static List<Object> tags(Object v) {
        List<Object> out = new ArrayList<>();
        if (v == null) return out;
        for (Object o : v instanceof String s ? List.of((Object[]) s.split(",")) : U.list(v)) {
            String t = String.valueOf(o).strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
            if (t.isEmpty() || out.contains(t)) continue;
            if (t.length() > MAX_TAG_LEN || out.size() >= MAX_TAGS) return null;
            out.add(t);
        }
        return out;
    }

    /** user-data/media/image-index.json: every image in one file (id, name, kind, tags, rig, file, licence, source), so
     *  an AI agent (or anything else) finds an image that's already here with one read, before looking anywhere else.
     *  Written again after every change; never versioned. */
    static Path indexPath() { return Layout.dir("images").getParent().resolve("image-index.json"); }

    static void writeIndex() {
        try {
            List<Object> all = new ArrayList<>();
            for (Object o : list(Store.IMAGES)) {
                Map<String, Object> x = U.map(o), e = new java.util.LinkedHashMap<>();
                for (String k : List.of("id", "name", "description", "aliases", "tags", "rig", "moves", "file", "source", "license", "license_name", "creator", "credit", "landing", "lottie", "transparent", "hidden", "parent", "accuracy", "created", "variant_id", "variant_name", "variant_description", "variant_tags", "drawn_facing")) if (x.get(k) != null && !"".equals(x.get(k))) e.put(k, x.get(k));
                e.put("kind", !U.str(x, "lottie").isEmpty() ? "lottie" : U.str(x, "file").toLowerCase(Locale.ROOT).endsWith(".svg") ? "svg" : "picture");
                e.put("url", "/user-data/" + U.str(x, "file"));
                List<Object> vs = new ArrayList<>();   // (2026-12-03) its variants: what a scene or card may pick
                for (Map<String, Object> v : Variants.list(x)) {
                    Map<String, Object> vo = U.obj("id", U.str(v, "id"), "name", U.str(v, "name"), "url", "/user-data/" + U.str(v, "file"));
                    if (U.truthy(v, "description")) vo.put("description", U.str(v, "description"));   // what's different about it (2026-12-03)
                    if (!U.list(v.get("tags")).isEmpty()) vo.put("tags", v.get("tags"));
                    vs.add(vo);
                }
                if (!vs.isEmpty()) e.put("variants", vs);
                all.add(e);
            }
            Map<String, Object> idx = U.obj("_note", "Every image in Pixel Studios (Catalog → Images), kept up to date by the studio. Check here first: use an image that's already here before searching online or making one.",
                    "updated", U.stamp(), "count", (long) all.size(), "images", all);
            Store.writeFileNow(indexPath(), Json.pretty(idx));
        } catch (IOException e) {
            System.err.println("Couldn't write the image index: " + e.getMessage());
        }
    }

    /** A new picture in the image library, from a file saved in user-data/; an SVG's rig parts are noted. */
    static Map<String, Object> addImage(String title, String saved, String source, List<Object> tags) throws IOException {
        Map<String, Object> e = U.obj("id", U.newId("img"), "name", title, "file", saved, "source", source, "tags", tags, "created", U.stamp());
        Transparency.note(e, Config.UD.resolve(saved));   // no background: it can be a prop
        if (saved.endsWith(".svg")) Images.noteRig(e, Config.UD.resolve(saved));
        syncRig(e);   // a rigged drawing is tagged "rigged"
        Store.IMAGES.put(U.str(e, "id"), e);
        saveImageAndIndex(e);
        return e;
    }

    /** Writes a Catalog image's record (the index is not rewritten). */
    static void saveImage(Map<String, Object> e) { Store.writeJson(imageDir().resolve(U.str(e, "id") + ".json"), e); }

    /** Writes a Catalog image's record, then the image index (user-data/media/image-index.json has every picture). */
    static void saveImageAndIndex(Map<String, Object> e) {
        saveImage(e);
        writeIndex();
    }

    /** (code review 2026-12-08 #10) Where a Catalog id (a sound, picture or variant) is named: your templates and blocks,
     *  projects, videos and their scenes, other pictures' movements (not skipImage) and your movements. sceneVoice: false
     *  leaves out a scene's own voice. */
    static List<String> usesOf(String id, String skipImage, boolean noSceneVoice) {
        List<String> out = new ArrayList<>();
        for (Map<String, Object> t : Templates.MY_TEMPLATES.values()) if (names(t, id)) out.add("template “" + U.str(t, "name") + "”");
        for (Map<String, Object> b : Templates.MY_BLOCKS.values()) if (names(b, id)) out.add("block “" + U.str(b, "name") + "”");
        for (Map<String, Object> p : Store.PROJECTS.values()) if (names(p, id)) out.add("project “" + U.str(p, "name") + "”");
        for (Map<String, Object> r : Store.REELS.values()) {
            Map<String, Object> top = new java.util.LinkedHashMap<>(r);
            top.remove("clips");
            if (names(top, id)) { out.add("video “" + U.str(r, "title") + "”"); continue; }
            for (Map<String, Object> c : U.maps(r.get("clips"))) {
                Map<String, Object> cc = c;
                if (noSceneVoice) { cc = new java.util.LinkedHashMap<>(c); cc.remove("voice"); }
                if (names(cc, id)) { out.add("a scene of “" + U.str(r, "title") + "”"); break; }
            }
        }
        if (skipImage != null) for (Map<String, Object> im : Store.IMAGES.values())
            if (!U.str(im, "id").equals(skipImage) && !U.str(im, "id").equals(id) && (names(im.get("moves"), id) || Variants.list(im).stream().anyMatch(v -> names(v.get("moves"), id))))
                out.add("picture “" + U.str(im, "name") + "” (its movements)");
        for (Map<String, Object> m : Movements.MINE.values()) if (names(m, id)) out.add("movement “" + U.str(m, "name") + "”");
        return out;
    }

    static String inUse(List<String> users) {
        return "It's used by " + String.join(", ", users.subList(0, Math.min(5, users.size()))) + (users.size() > 5 ? " and " + (users.size() - 5) + " more" : "") + ". Take it off them first.";
    }

    private static boolean names(Object o, String id) {
        if (o instanceof Map<?, ?> m) { for (Object v : m.values()) if (names(v, id)) return true; return false; }
        if (o instanceof List<?> l) { for (Object v : l) if (names(v, id)) return true; return false; }
        return o instanceof String s && s.equals(id);
    }

    /** Writes a Catalog audio's record. */
    static void saveAudio(Map<String, Object> a) { Store.writeJson(audioDir().resolve(U.str(a, "id") + ".json"), a); }

    /** (2026-12-02) A WAV made in the studio (a recorded or uploaded voice), moved into Catalog → Audios with its tags.
     *  Call under the lock. */
    static Map<String, Object> keepAudio(Path wav, String name, String kind, List<Object> tags, String note) throws IOException {
        Path dst = freeFile(audioDir().resolve("files"), name, ".wav");
        Files.move(wav, dst, StandardCopyOption.REPLACE_EXISTING);
        Map<String, Object> a = U.obj("id", U.newId("aud"), "name", name, "kind", kind, "file", Store.udRel(dst), "duration", Media.duration(dst),
                "created", U.stamp(), "note", note, "tags", new ArrayList<>(tags));
        Store.AUDIO.put(U.str(a, "id"), a);
        saveAudio(a);
        return a;
    }

    /** A file name that's free in dir, readable, from the name the owner gave (never replacing a file). */
    static Path freeFile(Path dir, String name, String ext) throws IOException {
        Files.createDirectories(dir);
        String base = name.replaceAll("[/\\\\:*?\"<>|\\p{Cntrl}]+", " ").strip();
        if (base.isEmpty()) base = "file";
        if (base.length() > 60) base = U.head(base, 60).strip();
        // (code review 2026-12-02 #33) a name handed out is kept for this run: two saves of one name at once (outside the
        // lock) each get their own file
        synchronized (GIVEN) {
            Path f = dir.resolve(base + ext);
            for (int n = 2; Files.exists(f) || GIVEN.contains(f); n++) f = dir.resolve(base + " (" + n + ")" + ext);
            GIVEN.add(f);
            return f;
        }
    }
    private static final java.util.Set<Path> GIVEN = new java.util.HashSet<>();

    /** Keep a picture already in user-data/media/images/ in the image library too (a copy, so each can go its own way). */
    static Map<String, Object> keepImage(Path src, String name, String source) throws IOException {
        String ext = src.toString().toLowerCase(Locale.ROOT).endsWith(".png") ? ".png" : ".jpg";
        Path dst = freeFile(Layout.dir("images").resolve("library"), name, ext);
        Files.copy(src, dst);
        Map<String, Object> e = U.obj("id", U.newId("img"), "name", name, "file", Store.udRel(dst), "source", source, "created", U.stamp());
        Transparency.note(e, dst);
        Store.IMAGES.put(U.str(e, "id"), e);
        saveImageAndIndex(e);
        return e;
    }

    // ------------------------------------------------------------ /api/audio, /api/images
    static Api.Resp route(Api.Req q) throws IOException {
        List<String> parts = q.parts();
        if (parts.isEmpty()) return null;
        Map<String, Object> body = q.body();
        if (parts.size() == 2 && parts.get(1).equals("tabs") && q.method().equals("POST") && TAB_FILES.containsKey(parts.get(0))) {   // the owner's tabs beside "All …"
            String media = parts.get(0), bad = tabsError(body.get("tabs"), media);
            if (bad != null) return Api.Resp.err(400, bad);
            List<Object> out = new ArrayList<>();
            for (Object o : U.list(body.get("tabs"))) {
                Map<String, Object> t = U.map(o), c = U.obj("id", U.truthy(t, "id") ? U.str(t, "id") : U.newId("it"), "name", U.str(t, "name").strip());
                List<Object> tg = new ArrayList<>();
                for (Object x : U.list(t.get("tags"))) if (!String.valueOf(x).isBlank()) tg.add(String.valueOf(x).strip().toLowerCase(Locale.ROOT));
                if (!tg.isEmpty()) c.put("tags", tg);
                if (U.truthy(t, "any")) c.put("any", true);
                if (!U.str(t, "q").isBlank()) c.put("q", U.str(t, "q").strip());
                if (!U.str(t, "kind").isEmpty()) c.put("kind", U.str(t, "kind"));
                out.add(c);
            }
            Store.writeJson(tabsPath(media), U.obj("tabs", out));
            return Api.Resp.ok(U.obj("tabs", out));
        }
        if (parts.get(0).equals("audio")) {
            if (q.is("POST", "audio", "upload")) {   // raw file, header X-Filename; ?name=&kind=music|voice
                Path name = Path.of(q.filename()).getFileName();
                String ext = Main.ext(name);
                if (q.upload() == null || !AUDIO_EXT.contains(ext)) return Api.Resp.err(400, "Choose an audio file (MP3, M4A, WAV, AAC, OGG or FLAC).");
                String title = q.query().getOrDefault("name", "").strip();
                if (title.isEmpty()) title = U.stem(name.toString());
                String kind = List.of("voice", "effect").contains(q.query().getOrDefault("kind", "")) ? q.query().get("kind") : "music";
                Path dst = freeFile(audioDir().resolve("files"), title, ext);
                Files.move(q.upload(), dst, StandardCopyOption.REPLACE_EXISTING);
                double d = Media.duration(dst);
                if (d <= 0) { Files.deleteIfExists(dst); return Api.Resp.err(400, "That file couldn't be read as audio."); }
                Map<String, Object> a = U.obj("id", U.newId("aud"), "name", title, "kind", kind, "file", Store.udRel(dst), "duration", d,
                        "created", U.stamp(), "note", "");
                List<Object> tg = tags(List.of(q.query().getOrDefault("tags", "").split(",")).stream().map(String::strip).filter(x -> !x.isEmpty()).map(x -> (Object) x).toList());
                if (tg != null && !tg.isEmpty()) a.put("tags", tg);   // (2026-12-02) e.g. "uploaded voice"
                Store.AUDIO.put(U.str(a, "id"), a);
                saveAudio(a);
                return Api.Resp.ok(audioOut(a));
            }
            if (parts.size() != 2) return null;
            Map<String, Object> a = Store.AUDIO.get(parts.get(1));
            if (a == null) return Api.Resp.err(404, "No such audio.");
            if (q.method().equals("POST")) {   // rename, kind, a note (for example its licence), details
                String bad = editError(body);
                if (bad != null) return Api.Resp.err(400, bad);
                applyEdit(a, body, true);
                if (List.of("music", "voice", "effect").contains(U.str(body, "kind"))) a.put("kind", U.str(body, "kind"));
                if (body.containsKey("note")) a.put("note", U.str(body, "note").strip());
                saveAudio(a);
                return Api.Resp.ok(audioOut(a));
            }
            if (q.method().equals("DELETE")) {
                // (code review 2026-12-08 #10) not while a template, scene, project, video, picture or movement uses it (their
                // saves would be refused after). A scene's own voice isn't counted: a missing voice is shown and made again.
                List<String> users = usesOf(U.str(a, "id"), "", true);
                if (!users.isEmpty()) return Api.Resp.err(400, inUse(users));
                toBin(Store.AUDIO, "audio", a, audioDir().resolve(U.str(a, "id") + ".json"), Bin.ud(U.str(a, "file")));
                return Api.Resp.ok(U.obj("ok", true));
            }
            return null;
        }
        if (parts.get(0).equals("images")) {
            if (q.is("POST", "images", "upload")) {
                if (q.upload() == null || !Images.EXT.contains(Main.ext(Path.of(q.filename())))) return Api.Resp.err(400, "Choose a picture.");
                String title = q.query().getOrDefault("name", "").strip();
                if (title.isEmpty()) title = U.stem(Path.of(q.filename()).getFileName().toString());
                List<Object> tags = tags(q.query().get("tags"));
                if (tags == null) return Api.Resp.err(400, TAGS_ERROR);
                String saved;
                try { saved = Images.save(q.upload(), q.filename(), "library", title, 2048); }
                catch (IllegalArgumentException x) { return Api.Resp.err(400, x.getMessage()); }
                return Api.Resp.ok(imageOut(addImage(title, saved, "upload", tags)));
            }
            if (q.is("POST", "images", "code")) {   // SVG drawn in code, pasted: {name, svg, tags?}
                String title = U.str(body, "name").strip();
                if (title.isEmpty() || title.length() > 80) return Api.Resp.err(400, "Give it a name of at most 80 characters.");
                List<Object> tags = tags(body.get("tags"));
                if (tags == null) return Api.Resp.err(400, TAGS_ERROR);
                String saved;
                try { saved = Images.saveSvg(Layout.dir("images").resolve("library"), U.str(body, "svg"), title); }
                catch (IllegalArgumentException x) { return Api.Resp.err(400, x.getMessage()); }
                return Api.Resp.ok(imageOut(addImage(title, saved, "code", tags)));
            }
            if (parts.size() == 3 && parts.get(2).equals("svg") && q.method().equals("POST")) {   // its drawing changed (the drawing desk, 2026-12-01)
                Map<String, Object> e = Store.IMAGES.get(parts.get(1));
                if (e == null) return Api.Resp.err(404, "No such picture.");
                if (!U.str(e, "file").startsWith("media/images/library/") || !U.str(e, "file").toLowerCase(java.util.Locale.ROOT).endsWith(".svg") || U.truthy(e, "lottie"))
                    return Api.Resp.err(400, "Only an SVG in Catalog → Images can be changed on the drawing desk.");
                String svg;
                if (Boolean.TRUE.equals(body.get("undo"))) {   // back to the drawing before the last change
                    String prev = U.str(U.map(e.get("edited")), "previous");
                    if (prev.isEmpty() || !Files.exists(Config.UD.resolve(prev))) return Api.Resp.err(400, "There's no earlier drawing to go back to.");
                    svg = Files.readString(Config.UD.resolve(prev));
                } else svg = U.str(body, "svg");
                try { Images.replaceSvg(e, svg); }
                catch (IllegalArgumentException x) { return Api.Resp.err(400, x.getMessage()); }
                Images.noteRig(e, Config.UD.resolve(U.str(e, "file")));
                syncRig(e);
                Transparency.note(e, Config.UD.resolve(U.str(e, "file")));
                e.put("updated", U.stamp());
                saveImageAndIndex(e);
                return Api.Resp.ok(imageOut(e));
            }
            if (parts.size() == 3 && parts.get(2).equals("crop") && q.method().equals("POST")) {   // cut a see-through picture's empty margins (2026-12-01)
                Map<String, Object> e = Store.IMAGES.get(parts.get(1));
                if (e == null) return Api.Resp.err(404, "No such picture.");
                String bad = cropError(e, body);
                if (bad != null) return Api.Resp.err(400, bad);
                try { Images.crop(e, U.num(body, "x"), U.num(body, "y"), U.num(body, "w"), U.num(body, "h")); }
                catch (IOException | RuntimeException x) { return Api.Resp.err(400, "It couldn't be cropped: " + x.getMessage()); }
                saveImageAndIndex(e);
                return Api.Resp.ok(imageOut(e));
            }
            if (parts.size() != 2) return null;
            Map<String, Object> e = Store.IMAGES.get(parts.get(1));
            if (e == null) return Api.Resp.err(404, "No such picture.");
            if (q.method().equals("POST")) {
                String bad0 = editError(body);
                if (bad0 != null) return Api.Resp.err(400, bad0);
                applyEdit(e, body, false);   // its tags below (marking it rigged reads its drawing)
                if (body.containsKey("fit")) {   // where the drawing really is in the picture (measured by the page), so scenes ignore its empty margins
                    Map<String, Object> f = U.map(body.get("fit"));
                    double x = U.num(f, "x"), y = U.num(f, "y"), w = U.num(f, "w"), h = U.num(f, "h"), ar = U.num(f, "ar");
                    if (body.get("fit") == null) e.remove("fit");
                    else if (x < 0 || y < 0 || w <= 0 || h <= 0 || x + w > 1.0001 || y + h > 1.0001 || ar <= 0 || ar > 20) return Api.Resp.err(400, "fit is {x, y, w, h} (parts of 1) and ar (width / height)");
                    else {
                        Map<String, Object> fit = U.obj("x", r4(x), "y", r4(y), "w", r4(w), "h", r4(h), "ar", r4(ar), "v", (long) U.num(f, "v"));
                        // an animation's: how much of its loop is blank, its fullest moment, its steady part [from, to] (parts
                        // of its loop). Kept since 2026-12-01; before, they were dropped, so a blank loop was never flagged.
                        for (String k : List.of("blank", "best")) if (f.get(k) instanceof Number n && n.doubleValue() >= 0 && n.doubleValue() <= 1) fit.put(k, r4(n.doubleValue()));
                        // a rigged picture's reach (2026-12-01): the box round everything it covers while its parts
                        // move (a sword swung up), in parts of the picture; it may go past the picture's own box
                        Map<String, Object> rc = U.map(f.get("reach"));
                        if (!rc.isEmpty()) {
                            double rx = U.num(rc, "x"), ry = U.num(rc, "y"), rw = U.num(rc, "w"), rh = U.num(rc, "h");
                            if (rw > 0 && rh > 0 && rw <= 6 && rh <= 6 && rx >= -3 && ry >= -3 && rx + rw <= 4 && ry + rh <= 4)
                                fit.put("reach", U.obj("x", r4(rx), "y", r4(ry), "w", r4(rw), "h", r4(rh)));
                        }
                        List<Object> seg = U.list(f.get("seg"));
                        if (seg.size() == 2 && seg.get(0) instanceof Number a && seg.get(1) instanceof Number b && a.doubleValue() >= 0 && b.doubleValue() <= 1 && a.doubleValue() < b.doubleValue())
                            fit.put("seg", new java.util.ArrayList<Object>(List.of(r4(a.doubleValue()), r4(b.doubleValue()))));
                        e.put("fit", fit);
                    }
                }
                if (body.containsKey("tags")) {
                    List<Object> tags = tags(body.get("tags"));   // checked by editError
                    if (tags.contains("rigged") && !U.list(e.get("tags")).contains("rigged")) {   // marked rigged by hand: its drawing is read again for named parts
                        List<String> rig = List.of();
                        if (U.str(e, "file").toLowerCase(Locale.ROOT).endsWith(".svg") && U.str(e, "lottie").isEmpty())
                            try { rig = Images.rigParts(Files.readString(Config.UD.resolve(U.str(e, "file")))); } catch (IOException | RuntimeException x) { rig = List.of(); }
                        if (rig.isEmpty()) return Api.Resp.err(400, "“" + U.str(e, "name") + "” can't be marked rigged: its drawing has no named parts (ps-head, ps-arm-l, ps-tail…), so nothing in it can move. Rig it first (✎ Edit → or Make an SVG → Paste SVG code → 🦴 Make it move), then add the tag.");
                        e.put("rig", new ArrayList<Object>(rig));
                    }
                    e.put("tags", tags);
                }
                if (body.containsKey("moves")) {   // a rigged picture's Movements (✎ Edit → Movements)
                    String bad = movesError(body.get("moves"), Movements.pictureType(e));
                    if (bad != null) return Api.Resp.err(400, bad);
                    if (body.get("moves") == null || (U.map(U.map(body.get("moves")).get("moves")).isEmpty() && U.list(U.map(body.get("moves")).get("custom")).isEmpty() && U.map(body.get("moves")).get("pose") == null)) e.remove("moves");   // (a pose alone is kept, 2026-12-09)
                    else e.put("moves", U.clean(U.map(body.get("moves"))));
                }
                saveImageAndIndex(e);
                return Api.Resp.ok(imageOut(e));
            }
            if (q.method().equals("DELETE")) {
                List<String> users = usesOf(U.str(e, "id"), U.str(e, "id"), false);   // (code review 2026-12-08 #10)
                for (Map<String, Object> v : Variants.list(e)) for (String u : usesOf(U.str(v, "id"), U.str(e, "id"), false)) if (!users.contains(u)) users.add(u);
                if (!users.isEmpty()) return Api.Resp.err(400, inUse(users));
                List<Path> files = new ArrayList<>(java.util.Arrays.asList(Bin.picture(U.str(e, "file")), SavedAnimations.owned(U.str(e, "lottie"))));
                for (Map<String, Object> v : Variants.list(e)) { files.add(Bin.picture(U.str(v, "file"))); files.add(Bin.ud(U.str(v, "model"))); }   // its variants go with it
                files.add(Bin.ud(U.str(e, "model")));   // (2026-12-03) a 3D model's .glb goes with its poster (and comes back with it)
                toBin(Store.IMAGES, "image", e, imageDir().resolve(U.str(e, "id") + ".json"), files.toArray(new Path[0]));
                writeIndex();
                return Api.Resp.ok(U.obj("ok", true));
            }
        }
        return null;
    }

    // ------------------------------------------------------------ a video's audio tracks
    /** Why a video's audio setting can't be used, or null. */
    static String audioError(Object o) {
        if (o == null) return null;
        if (!(o instanceof Map)) return "audio must be an object";
        Map<String, Object> a = U.map(o);
        if (a.get("clip_volume") != null && (U.num(a, "clip_volume") < 0 || U.num(a, "clip_volume") > 200)) return "clip_volume must be 0 to 200 (%)";
        List<Map<String, Object>> ts = U.maps(a.get("tracks"));
        if (ts.size() > 8) return "at most 8 sounds";
        for (Map<String, Object> t : ts) {
            if (!Store.AUDIO.containsKey(U.str(t, "id"))) return "there's no audio '" + U.str(t, "id") + "' in Connections";
            if (U.num(t, "volume") < 0 || U.num(t, "volume") > 300) return "a sound's volume must be 0 to 300 (%)";
            for (String k : List.of("start", "end", "offset", "fade_in", "fade_out")) if (U.num(t, k) < 0) return k + " can't be negative";
            if (U.num(t, "end") > 0 && U.num(t, "end") < U.num(t, "start") + 0.2) return "a sound must end after it starts";
        }
        return null;
    }

    /** A video's background music: {id: an audio file, volume 0–100 % (low: 12 by default), fade_in, fade_out 0–10 s}, or null. */
    static String backgroundError(Object o) {
        if (o == null) return null;
        if (!(o instanceof Map)) return "background_music must be {id, volume?, fade_in?, fade_out?} or null";
        Map<String, Object> b = U.map(o);
        if (!Store.AUDIO.containsKey(U.str(b, "id"))) return "there's no audio '" + U.str(b, "id") + "' in Connections";
        if (b.get("volume") != null && (U.num(b, "volume") < 0 || U.num(b, "volume") > 100)) return "its volume must be 0 to 100 (%)";
        for (String k : List.of("fade_in", "fade_out")) if (b.get(k) != null && (U.num(b, k) < 0 || U.num(b, k) > 10)) return k + " must be 0 to 10 s";
        return null;
    }

    /** The video's sound with its background music added: from the start to the end, looped, quietly under everything. */
    static Map<String, Object> withBackground(Map<String, Object> audio, Map<String, Object> reel) {
        Map<String, Object> b = U.map(reel.get("background_music"));
        String id = U.str(b, "id");
        if (id.isEmpty() || !Store.AUDIO.containsKey(id)) return audio;
        List<Map<String, Object>> tracks = new ArrayList<>(U.maps(audio == null ? null : audio.get("tracks")));
        for (Map<String, Object> t : tracks) if (U.str(t, "id").equals(id)) return audio;   // already one of its sounds
        tracks.add(U.obj("id", id, "volume", b.get("volume") == null ? 12.0 : U.num(b, "volume"), "start", 0.0, "offset", 0.0, "loop", true,
                "fade_in", b.get("fade_in") == null ? 1.0 : U.num(b, "fade_in"), "fade_out", b.get("fade_out") == null ? 2.0 : U.num(b, "fade_out"), "background", true));
        Map<String, Object> out = new java.util.LinkedHashMap<>(audio == null ? U.obj("clip_volume", 100.0) : audio);
        out.put("tracks", tracks);
        return out;
    }

    static final List<String> MODES = List.of("clips", "music", "mix");

    /** A project's sound for its videos: {mode: clips (their own sound only) | music (music instead; clips start muted) |
     *  mix (music over the clips' sound), pool: [audio ids, given out in turn to new videos], volume, loop, fade_in, fade_out, site}. */
    static String projectAudioError(Object o) {
        if (o == null) return null;
        if (!(o instanceof Map)) return "audio must be an object";
        Map<String, Object> a = U.map(o);
        if (a.get("mode") != null && !MODES.contains(U.str(a, "mode"))) return "mode must be clips, music or mix";
        for (Object id : U.list(a.get("pool"))) if (!Store.AUDIO.containsKey(String.valueOf(id))) return "there's no audio '" + id + "' in Connections";
        if (U.num(a, "volume") < 0 || U.num(a, "volume") > 300) return "volume must be 0 to 300 (%)";
        if (U.num(a, "fade_in") < 0 || U.num(a, "fade_out") < 0) return "fades can't be negative";
        if (U.truthy(a, "site") && !"audio".equals(Config.siteKind(Config.allSites().get(U.str(a, "site"))))) return "site must be one of Catalog → Audios";
        return null;
    }

    /** What a video sounds like: its own setting, else the project's (with the music it was given in turn). */
    static Map<String, Object> audioFor(Map<String, Object> project, Map<String, Object> reel) {
        if (reel.get("audio") instanceof Map<?, ?> own) return U.map(own);
        Map<String, Object> pa = U.map(project == null ? null : project.get("audio"));
        String mode = U.str(pa, "mode");
        if (mode.isEmpty() || mode.equals("clips")) return null;
        String pick = U.str(reel, "audio_pick");
        if (!Store.AUDIO.containsKey(pick)) return null;
        Map<String, Object> t = U.obj("id", pick, "volume", pa.get("volume") == null ? (mode.equals("mix") ? 35.0 : 100.0) : U.num(pa, "volume"),
                "start", 0.0, "offset", 0.0, "loop", !pa.containsKey("loop") || U.truthy(pa, "loop"), "fade_in", U.num(pa, "fade_in"), "fade_out", pa.get("fade_out") == null ? 1.0 : U.num(pa, "fade_out"));
        return U.obj("clip_volume", 100.0, "tracks", List.of(t), "from_project", true);
    }

    /** A new video gets the next music and picture from the project's pools (round robin). Call under the lock. */
    static void assignPicks(Map<String, Object> project, Map<String, Object> reel) {
        Map<String, Object> rr = U.map(project.get("rr"));
        List<Object> pool = U.list(U.map(project.get("audio")).get("pool"));
        if (!pool.isEmpty()) {
            long n = (long) U.num(rr, "audio");
            reel.put("audio_pick", String.valueOf(pool.get((int) (n % pool.size()))));
            rr.put("audio", n + 1);
        }
        List<Object> pics = U.list(project.get("thumb_pool"));
        if (!pics.isEmpty() && "pool".equals(U.str(project, "thumb_mode"))) {
            long n = (long) U.num(rr, "thumb");
            reel.put("thumb_pick", String.valueOf(pics.get((int) (n % pics.size()))));
            rr.put("thumb", n + 1);
        }
        if (!rr.isEmpty()) { project.put("rr", rr); Store.saveProject(project); }
    }

    /**
     * A video's sound with each scene's voice added (clip.voice, made by the studio): every voice plays from its scene's
     * start in the finished video (0.15 s in, as the scene's words are timed) to the scene's end, worked out at Build from
     * the clips joined, in their order and at their lengths (trims, cuts and speed included), so reordering or a new
     * length needs nothing else. A voice already among the video's tracks (added by hand) isn't added again.
     * Other tracks (music) are kept as they are. Returns audio unchanged when there's no voice to add.
     */
    static Map<String, Object> withVoices(Map<String, Object> audio, List<Map<String, Object>> clips, List<Media.Part> parts) { return withVoices(audio, clips, parts, 100); }
    /** voiceVolume: the video's voice volume (%), 100 = as made (2026-12-02). */
    static Map<String, Object> withVoices(Map<String, Object> audio, List<Map<String, Object>> clips, List<Media.Part> parts, double voiceVolume) {
        List<Map<String, Object>> tracks = new ArrayList<>(U.maps(audio == null ? null : audio.get("tracks")));
        java.util.Set<String> have = new java.util.HashSet<>();
        for (Map<String, Object> t : tracks) have.add(U.str(t, "id"));
        double at = 0;
        int added = 0;
        for (int i = 0; i < clips.size() && i < parts.size(); i++) {
            Media.Part p = parts.get(i);
            double full = p.duration() > 0 ? p.duration() : Math.max(0.1, Media.duration(p.src())), len = p.length(full);
            String id = U.str(U.map(clips.get(i).get("voice")), "audio");
            if (!id.isEmpty() && Store.AUDIO.containsKey(id) && !have.contains(id)) {
                double start = at + Math.min(0.15, len / 4);
                tracks.add(U.obj("id", id, "volume", voiceVolume, "start", start, "end", at + len, "offset", 0.0, "loop", false, "fade_out", 0.05, "voice", true));
                have.add(id);
                added++;
            }
            // (2026-12-08) its voice pieces after the first, where the page timed them (seconds into the scene as drawn),
            // after its trim and speed; one that starts in a cut-off part is left out, one running past the scene's end stops there
            java.util.Set<String> pieces = new java.util.HashSet<>();   // (code review 2026-12-08 #22) only the pieces it has now
            for (Map<String, Object> pc : U.maps(clips.get(i).get("voice_more"))) pieces.add(U.str(pc, "audio"));
            for (Map<String, Object> x : U.maps(clips.get(i).get("voice_times"))) {
                String pid = U.str(x, "audio");
                if (!Store.AUDIO.containsKey(pid) || !pieces.contains(pid)) continue;
                double t = (U.num(x, "at") - p.start()) / p.speed();
                if (t < 0 || t > len - 0.05) continue;
                tracks.add(U.obj("id", pid, "volume", voiceVolume, "start", at + t, "end", at + len, "offset", 0.0, "loop", false, "fade_out", 0.05, "voice", true));
                added++;
            }
            at += len;
        }
        if (added == 0) return audio;
        Map<String, Object> out = new java.util.LinkedHashMap<>(audio == null ? U.obj("clip_volume", 100.0) : audio);
        out.put("tracks", tracks);
        return out;
    }

    /**
     * Each scene's sound effects (its template's or its own SFX, timed by the page: clip.sfx_times [{audio, at, volume}],
     * seconds into the scene as drawn) placed at its scene in the joined video, after its trim and speed; one that falls
     * in a cut-off part is left out. Other tracks stay as they are.
     */
    static Map<String, Object> withSfx(Map<String, Object> audio, List<Map<String, Object>> clips, List<Media.Part> parts) {
        List<Map<String, Object>> tracks = new ArrayList<>(U.maps(audio == null ? null : audio.get("tracks")));
        double at = 0;
        int added = 0;
        for (int i = 0; i < clips.size() && i < parts.size(); i++) {
            Media.Part p = parts.get(i);
            double full = p.duration() > 0 ? p.duration() : Math.max(0.1, Media.duration(p.src())), len = p.length(full);
            for (Map<String, Object> x : U.maps(clips.get(i).get("sfx_times"))) {
                String id = U.str(x, "audio");
                if (!Store.AUDIO.containsKey(id)) continue;
                double t = (U.num(x, "at") - p.start()) / p.speed();   // in the scene as it's kept
                if (t < 0 || t > len - 0.05) continue;
                tracks.add(U.obj("id", id, "volume", x.get("volume") == null ? 100.0 : U.num(x, "volume"), "start", at + t, "offset", 0.0, "loop", false, "fade_out", 0.05, "sfx", true));
                added++;
            }
            at += len;
        }
        if (added == 0) return audio;
        Map<String, Object> out = new java.util.LinkedHashMap<>(audio == null ? U.obj("clip_volume", 100.0) : audio);
        out.put("tracks", tracks);
        return out;
    }

    /**
     * The extra inputs and filter text that mix a video's tracks into its sound: [a] (the joined clips' sound) becomes
     * [aout]. Returns null when there's nothing to add.
     */
    static String mix(Map<String, Object> audio, double total, List<String> inputs, int next) {
        if (audio == null) return null;
        List<Map<String, Object>> ts = new ArrayList<>();
        for (Map<String, Object> t : U.maps(audio.get("tracks"))) if (Store.AUDIO.containsKey(U.str(t, "id"))) ts.add(t);
        double cv = audio.get("clip_volume") == null ? 100 : U.num(audio, "clip_volume");
        if (ts.isEmpty() && cv == 100 && !"normal".equals(U.str(audio, "loudness"))) return null;
        StringBuilder f = new StringBuilder(String.format(Locale.ROOT, "[a]volume=%.2f[a0];", cv / 100));
        StringBuilder mixIn = new StringBuilder("[a0]");
        int k = 0;
        for (Map<String, Object> t : ts) {
            Path file = Config.UD.resolve(U.str(Store.AUDIO.get(U.str(t, "id")), "file"));
            if (U.truthy(t, "loop")) inputs.addAll(List.of("-stream_loop", "-1"));
            inputs.addAll(List.of("-i", file.toString()));
            long delay = Math.round(U.num(t, "start") * 1000);
            double vol = t.get("volume") == null ? 100 : U.num(t, "volume");
            // how long it plays: until its end time, else to the end of the video; fades at both ends of that
            double len = U.num(t, "end") > U.num(t, "start") ? U.num(t, "end") - U.num(t, "start") : Math.max(0.2, total - U.num(t, "start"));
            double fi = Math.min(U.num(t, "fade_in"), len / 2), fo = Math.min(U.num(t, "fade_out"), len / 2);
            String fades = (fi > 0 ? String.format(Locale.ROOT, ",afade=t=in:st=0:d=%.2f", fi) : "")
                    + (fo > 0 ? String.format(Locale.ROOT, ",afade=t=out:st=%.3f:d=%.2f", len - fo, fo) : "");
            f.append(String.format(Locale.ROOT, "[%d:a:0]atrim=start=%.3f,asetpts=PTS-STARTPTS,atrim=duration=%.3f,aresample=44100,aformat=sample_fmts=fltp:channel_layouts=stereo,volume=%.2f%s,adelay=%d|%d[t%d];",
                    next + k, U.num(t, "offset"), len, vol / 100, fades, delay, delay, k));
            mixIn.append("[t").append(k).append(']');
            k++;
        }
        double fade = Math.max(0, total - 1);
        // (2026-12-02) levelled to about -16 LUFS when the video asks for it; always a limiter at -1 dB last, so a raised voice
        // plus effects can't clip
        String level = "normal".equals(U.str(audio, "loudness")) ? ",loudnorm=I=-16:TP=-1.5:LRA=11,aresample=44100" : "";
        f.append(mixIn).append(String.format(Locale.ROOT, "amix=inputs=%d:duration=first:normalize=0%s,alimiter=limit=0.891:level=false,afade=t=out:st=%.3f:d=1[aout]", k + 1, level, fade));
        return f.toString();
    }

    // ------------------------------------------------------------ captioned version
    /** /reels/&lt;id&gt;/captions: POST {site} (waiting for it from that site) or {use}; POST …/captions/upload; DELETE. Under the lock. */
    static Api.Resp captionRoute(Api.Req q, Map<String, Object> reel, List<String> sub) throws IOException {
        if (sub.isEmpty() || !sub.get(0).equals("captions")) return null;
        Map<String, Object> body = q.body();
        Map<String, Object> cap = U.map(reel.get("captioned"));
        if (q.method().equals("DELETE") && sub.size() == 1) {   // (code review 2026-12-02 #8) into Recently deleted
            if (U.truthy(cap, "file")) Bin.put("file", "Captioned version of “" + U.str(reel, "title") + "”", List.of(Config.UD.resolve(U.str(cap, "file"))), U.obj("reel", U.str(reel, "id")));
            reel.remove("captioned");
            Store.saveReel(reel);
            return Api.Resp.ok(Model.reelOut(reel));
        }
        if (!q.method().equals("POST")) return null;
        if (sub.size() == 2 && sub.get(1).equals("upload")) {
            String ext = Main.ext(Path.of(q.filename()));
            if (q.upload() == null || !Main.VIDEO_EXT.contains(ext)) return Api.Resp.err(400, "Choose a video file.");
            attachCaptioned(reel, q.upload(), U.str(cap, "site"), ext);
            return Api.Resp.ok(Model.reelOut(reel));
        }
        if (sub.size() != 1) return null;
        if (body.containsKey("use")) {
            if (!U.truthy(cap, "file")) return Api.Resp.err(400, "There's no captioned version yet.");
            cap.put("use", U.truthy(body, "use"));
        } else {
            String site = U.str(body, "site");
            if (captionsOff(reel)) return Api.Resp.err(400, "This video is set to no captions. Choose a caption site for it first.");
            Map<String, Object> s = Config.allSites().get(site);
            if (s == null || !Config.siteKind(s).equals("captions")) return Api.Resp.err(400, "Pick a site from Connections → Captions.");
            if (!U.truthy(reel, "final")) return Api.Resp.err(400, "Build the video first: the caption site needs the finished video.");
            cap.put("site", site);
            cap.put("status", "waiting");
            cap.put("since", U.now());
        }
        reel.put("captioned", cap);
        Store.saveReel(reel);
        return Api.Resp.ok(Model.reelOut(reel));
    }

    /** The captioned video arrived (from the downloads watcher or an upload): keep it next to final.mp4. Under the lock. */
    static void attachCaptioned(Map<String, Object> reel, Path src, String site, String ext) throws IOException {
        Map<String, Object> cap = U.map(reel.get("captioned"));
        Path dst = Store.reelDir(reel).resolve("captioned-" + U.hex(3) + ext);
        Files.move(src, dst, StandardCopyOption.REPLACE_EXISTING);
        if (U.truthy(cap, "file") && !U.str(cap, "file").equals(Store.udRel(dst)))   // the one it replaces: into Recently deleted (2026-12-02)
            Bin.put("file", "Captioned version of “" + U.str(reel, "title") + "”", List.of(Config.UD.resolve(U.str(cap, "file"))), U.obj("reel", U.str(reel, "id")));
        cap.put("file", Store.udRel(dst));
        cap.put("site", site);
        cap.put("status", "ready");
        cap.put("use", true);
        cap.put("stale", false);
        cap.put("duration", Media.duration(dst));
        cap.put("made", U.stamp());
        cap.put("from", captionSource(reel));   // (2026-12-08) which Final video it was made from: switching back to it makes it current again
        cap.remove("since");
        reel.put("captioned", cap);
        Store.saveReel(reel);
    }

    /** The Final video a captioned version is made from: its file and when it was built. */
    static String captionSource(Map<String, Object> reel) { return U.str(reel, "final") + "|" + U.str(reel, "final_built"); }

    /** No captions for this video: its own choice (reel.captions = "none"), else its project's (caption_site = "none"). */
    static boolean captionsOff(Map<String, Object> reel) {
        String own = U.str(reel, "captions");
        return own.isEmpty() ? U.str(Model.project(reel), "caption_site").equals("none") : own.equals("none");
    }

    /** The file that's posted: the captioned version when it's there, chosen and current (and captions aren't off); otherwise final.mp4. */
    static Path postFile(Map<String, Object> reel) {
        Map<String, Object> cap = U.map(reel.get("captioned"));
        if (!captionsOff(reel) && U.truthy(cap, "use") && U.truthy(cap, "file") && !U.truthy(cap, "stale") && Files.isRegularFile(Config.UD.resolve(U.str(cap, "file"))))
            return Config.UD.resolve(U.str(cap, "file"));
        return Config.UD.resolve(U.str(reel, "final"));
    }
}
