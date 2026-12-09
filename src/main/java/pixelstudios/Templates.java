package pixelstudios;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Templates for scenes the studio makes itself (Resources → Templates, shared by every project).
 *
 * <p>A <b>block</b> is a style and motion preset of one kind (a layout, background, character move, big text, captions,
 * camera move, transition or sound), never a picture: pictures come from the scene's story items. Built-in blocks are
 * part of the app (templates/blocks.json); the owner's own are copies with their own values, one file each in
 * user-data/templates/blocks/&lt;kind&gt;/&lt;id&gt;.json: {id, kind, base (the built-in block it moves like), name, note, values}.
 *
 * <p>A <b>template</b> picks one block per slot and may set their settings for itself: {id, name, note, slots: {kind:
 * block id}, settings: {kind: {key: value}}}. Built-in ones are in templates/templates.json; the owner's in
 * user-data/templates/templates/&lt;id&gt;.json. What a template <b>needs</b> (characters, a place picture, on-screen
 * text) is worked out from its blocks, and each scene is checked against it.
 *
 * <p>Projects choose the templates they use ({@code templates}) and a default ({@code template}); a video may add more
 * and choose its own, and its own {@code sound} block over the template's; a scene picks a {@code template} and may
 * change parts of it ({@code overrides: {kind: block id}}).
 */
final class Templates {
    private Templates() {}

    static final List<String> SLOTS = List.of("layout", "background", "character", "things", "big_text", "captions", "camera", "transition", "sound");
    /** Every kind of block: the slots, and background elements (2026-12-01: actions a template's Background → Elements
     *  gives pictures to; not a slot: a template has a list of them, {@link #elementsError}). */
    static final String ELEMENT = "bg_element";
    static final List<String> BLOCK_KINDS = java.util.stream.Stream.concat(SLOTS.stream(), java.util.stream.Stream.of(ELEMENT)).toList();
    private static Map<String, Object> builtinFile, builtinTemplatesFile;
    static final Map<String, Map<String, Object>> MY_BLOCKS = new LinkedHashMap<>(), MY_TEMPLATES = new LinkedHashMap<>();
    private static boolean loaded;
    /** The block a slot gets in a template made before that slot existed (things: small in the corners, as they were). */
    static final Map<String, String> SLOT_DEFAULTS = Map.of("things", "things-corners");

    static Path dir() { return Layout.dir("templates"); }   // user-data/catalog/ (Catalog)
    static Path blockPath(String kind, String id) { return dir().resolve("blocks").resolve(kind).resolve(id + ".json"); }
    static Path templatePath(String id) { return dir().resolve("templates").resolve(id + ".json"); }

    private static Map<String, Object> readApp(String name) {
        return Store.readJson(Config.APP.resolve("templates").resolve(name), U.obj());
    }

    /** The owner's blocks and templates, read once (then kept in step with every change). */
    static synchronized void load() {
        if (loaded) return;
        loaded = true;
        builtinFile = readApp("blocks.json");
        builtinTemplatesFile = readApp("templates.json");
        for (String kind : BLOCK_KINDS) Store.loadDir(dir().resolve("blocks").resolve(kind), MY_BLOCKS);
        Store.loadDir(dir().resolve("templates"), MY_TEMPLATES);
        for (Map<String, Object> t : U.maps(builtinTemplatesFile.get("templates"))) fillSlots(t);
        for (Map<String, Object> t : MY_TEMPLATES.values()) fillSlots(t);
    }

    /** A slot added since the template was made gets its default block (in memory; the file is rewritten when it's saved). */
    static void fillSlots(Map<String, Object> t) {
        Map<String, Object> slots = new LinkedHashMap<>(U.map(t.get("slots")));
        boolean added = false;
        for (Map.Entry<String, String> e : SLOT_DEFAULTS.entrySet()) if (!slots.containsKey(e.getKey())) { slots.put(e.getKey(), e.getValue()); added = true; }
        if (added) t.put("slots", slots);
    }

    static synchronized void reload() { loaded = false; MY_BLOCKS.clear(); MY_TEMPLATES.clear(); TAGS = null; load(); }

    // ------------------------------------------------------------ the owner's tags on templates and blocks (built-in ones too)
    // user-data/templates/tags.json = {template or block id: [tag, ...]}, filtered by in Catalog → Templates / Motion Instructions.
    private static Map<String, Object> TAGS = null;
    static Path tagsPath() { return dir().resolve("tags.json"); }
    static synchronized Map<String, Object> tagsMap() {
        if (TAGS == null) TAGS = new LinkedHashMap<>(Store.readJson(tagsPath(), U.obj()));
        return TAGS;
    }
    static List<Object> tagsOf(String id) { return U.list(tagsMap().get(id)); }
    private static Map<String, Object> withTags(Map<String, Object> x) { if (x != null) x.put("tags", tagsOf(U.str(x, "id"))); return x; }

    static List<Map<String, Object>> builtinBlocks() { load(); return U.maps(builtinFile.get("blocks")); }
    static List<Map<String, Object>> builtinTemplates() { load(); return U.maps(builtinTemplatesFile.get("templates")); }

    static Map<String, Object> builtinBlock(String id) {
        for (Map<String, Object> b : builtinBlocks()) if (U.str(b, "id").equals(id)) return b;
        return null;
    }

    /** A block as the page sees it: its settings (with the owner's values as their defaults), what it needs, whose it is. */
    static Map<String, Object> block(String id) {
        load();
        Map<String, Object> b = builtinBlock(id);
        if (b != null) { Map<String, Object> o = new LinkedHashMap<>(b); o.put("builtin", true); return o; }
        Map<String, Object> mine = MY_BLOCKS.get(id);
        if (mine == null) return null;
        Map<String, Object> base = builtinBlock(U.str(mine, "base"));
        if (base == null) return null;
        Map<String, Object> o = new LinkedHashMap<>(base);
        o.put("id", id); o.put("name", U.str(mine, "name")); o.put("note", U.str(mine, "note")); o.put("base", U.str(mine, "base"));
        o.put("builtin", false); o.put("created", U.str(mine, "created"));
        Map<String, Object> vals = U.map(mine.get("values"));
        List<Object> settings = new ArrayList<>();
        for (Map<String, Object> s : U.maps(base.get("settings"))) {
            Map<String, Object> c = new LinkedHashMap<>(s);
            if (vals.containsKey(U.str(s, "key"))) c.put("default", vals.get(U.str(s, "key")));
            settings.add(c);
        }
        o.put("settings", settings);
        if (mine.get("custom") instanceof Map<?, ?> c) {   // its own movement: what the page draws, and words for a renderer or a model
            o.put("custom", c);
            Map<String, Object> cm = U.map(c);
            o.put("instruction", U.str(o, "instruction") + " Also, its own movement on the " + U.str(o, "kind").replace('_', ' ') + ": CSS keyframes {" + U.str(cm, "keyframes")
                    + "} over " + U.num(cm, "duration") + " s" + (U.num(cm, "delay") > 0 ? ", starting at " + U.num(cm, "delay") + " s" : "")
                    + ("end".equals(U.str(cm, "at")) ? ", timed to end with the scene" : "") + (U.truthy(cm, "loop") ? ", repeating" : "") + ".");
        }
        return o;
    }

    /** Kinds of block that can have a movement of their own, and what it may animate. */
    static final List<String> CUSTOM_KINDS = List.of("background", "character", "things", "big_text", "camera", "transition");
    static String customError(String kind, Object v) {
        if (v == null) return null;
        if (!CUSTOM_KINDS.contains(kind)) return "A " + kind.replace('_', ' ') + " block can't have a movement of its own.";
        if (!(v instanceof Map)) return "custom must be {keyframes, duration, delay?, easing?, loop?, at?}";
        Map<String, Object> c = U.map(v);
        for (String k : c.keySet()) if (!List.of("keyframes", "duration", "delay", "easing", "loop", "at").contains(k)) return "custom: unknown part '" + k + "'";
        String kf = U.str(c, "keyframes").strip();
        if (kf.isEmpty() || kf.length() > 3000) return "Write its keyframes (at most 3,000 characters), e.g. from{opacity:0}to{opacity:1}";
        if (!kf.matches("[\\sa-z0-9%,.(){}:;#+\\-]*")) return "Keyframes may use only letters, numbers, % , . ( ) { } : ; # + and -";
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("([a-z-]+)\\s*:").matcher(kf);
        while (m.find()) if (!List.of("transform", "translate", "rotate", "scale", "opacity", "filter").contains(m.group(1))) return "Keyframes may change only transform, translate, rotate, scale, opacity and filter (not " + m.group(1) + ")";
        int open = 0;
        for (char ch : kf.toCharArray()) { if (ch == '{') open++; if (ch == '}') open--; if (open < 0) return "Keyframes: a } without its {"; }
        if (open != 0) return "Keyframes: every { needs its }";
        if (!(c.get("duration") instanceof Number d) || d.doubleValue() < 0.1 || d.doubleValue() > 60) return "duration is 0.1 to 60 s";
        if (c.get("delay") != null && (!(c.get("delay") instanceof Number dl) || dl.doubleValue() < 0 || dl.doubleValue() > 60)) return "delay is 0 to 60 s";
        if (c.get("easing") != null && !List.of("linear", "ease", "ease-in", "ease-out", "ease-in-out").contains(U.str(c, "easing"))) return "easing is linear, ease, ease-in, ease-out or ease-in-out";
        if (c.get("loop") != null && !(c.get("loop") instanceof Boolean)) return "loop is true or false";
        if (c.get("at") != null && !List.of("start", "end").contains(U.str(c, "at"))) return "at is start or end";
        return null;
    }

    static List<Object> allBlocks() {
        load();
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> b : builtinBlocks()) out.add(withTags(block(U.str(b, "id"))));
        for (String id : MY_BLOCKS.keySet()) { Map<String, Object> b = block(id); if (b != null) out.add(withTags(b)); }
        return out;
    }

    static Map<String, Object> rawTemplate(String id) {
        load();
        for (Map<String, Object> t : builtinTemplates()) if (U.str(t, "id").equals(id)) return t;
        return MY_TEMPLATES.get(id);
    }

    static boolean isBuiltinTemplate(String id) { return builtinTemplates().stream().anyMatch(t -> U.str(t, "id").equals(id)); }

    /** A template as the page sees it, with what it needs and whose it is. */
    static Map<String, Object> template(String id) {
        Map<String, Object> t = rawTemplate(id);
        if (t == null) return null;
        Map<String, Object> o = new LinkedHashMap<>(t);
        o.remove("_v"); o.remove("_at");
        if (!o.containsKey("settings")) o.put("settings", U.obj());
        o.put("builtin", isBuiltinTemplate(id));
        o.put("needs", needs(t));
        o.put("instructions", (specText(slotsSpec(t, U.obj(), U.obj())) + "\n" + elementsText(elementsSpec(t.get("elements")))).strip());   // what a renderer or a model follows
        if (U.truthy(t, "instructions_own")) o.put("instructions", U.str(t, "instructions_own") + "\n\n" + U.str(o, "instructions"));   // the owner's words first
        return o;
    }

    static List<Object> allTemplates() {
        load();
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> t : builtinTemplates()) out.add(withTags(template(U.str(t, "id"))));
        for (String id : MY_TEMPLATES.keySet()) out.add(withTags(template(id)));
        return out;
    }

    /** For /state: the kinds of block, every block and every template. */
    static Map<String, Object> out() {
        load();
        return U.obj("kinds", builtinFile.get("kinds"), "blocks", allBlocks(), "templates", allTemplates());
    }

    // ------------------------------------------------------------ names → ids (scripts may name them)
    /** A template's id from its id or name (any case), or null. */
    static String resolve(Object v) {
        if (v == null) return null;
        String s = String.valueOf(v).strip();
        if (s.isEmpty()) return null;
        if (rawTemplate(s) != null) return s;
        for (Object o : allTemplates()) if (U.str(U.map(o), "name").equalsIgnoreCase(s)) return U.str(U.map(o), "id");
        return null;
    }

    /** A block's id of that kind from its id or name, or null. */
    static String resolveBlock(String kind, Object v) {
        if (v == null) return null;
        String s = String.valueOf(v).strip();
        Map<String, Object> b = block(s);
        if (b != null) return U.str(b, "kind").equals(kind) ? s : null;
        for (Object o : allBlocks()) { Map<String, Object> x = U.map(o); if (U.str(x, "kind").equals(kind) && U.str(x, "name").equalsIgnoreCase(s)) return U.str(x, "id"); }
        return null;
    }

    // ------------------------------------------------------------ what a template needs
    /** {characters: n, place: required | optional | none, text: required | optional | none}, from its blocks. */
    static Map<String, Object> needs(Map<String, Object> t) {
        Map<String, Object> slots = U.map(t.get("slots"));
        Map<String, Object> layout = block(U.str(slots, "layout")), bg = block(U.str(slots, "background")), text = block(U.str(slots, "big_text"));
        Map<String, Object> ln = U.map(layout == null ? null : layout.get("needs")), bn = U.map(bg == null ? null : bg.get("needs"));
        boolean textOnly = U.truthy(ln, "text");
        boolean bgPlace = bn.containsKey("place") ? U.truthy(bn, "place") : true;
        String place = !bgPlace ? "none" : textOnly ? "optional" : "required";
        String txt = text != null && "none".equals(U.str(text, "motion")) ? "none" : textOnly ? "required" : "optional";
        Map<String, Object> out = U.obj("characters", (long) U.num(ln, "characters"), "place", place, "text", txt);
        if (t.get("cast") instanceof Map<?, ?> cm && U.map(cm).get("characters") instanceof List<?> cl) out.put("characters", (long) cl.size());   // its cast's characters
        Map<String, Object> own = U.map(t.get("needs_own"));   // what the owner set (the template page's What it needs)
        if (own.get("characters") instanceof Number n) out.put("characters", n.longValue());
        for (String k : List.of("place", "text")) if (List.of("required", "optional", "none").contains(U.str(own, k))) out.put(k, U.str(own, k));
        return out;
    }

    /** A template's cast: {characters?: [{x?: -150–250 %, lift?: -30–60 %, size?: 5–150 %, flip?, delay?: 0–30 s, block?: a
     *  Characters block, …}] (0 to MAX_CHARS; its count is how many characters it shows), things?: {size?: 25–300 %, max?,
     *  count?, items?}} (ranges in PLACE_X, LIFT, DOWN, CHAR_SIZE, THING_SIZE). */
    static String castError(Object v) {
        if (v == null) return null;
        if (!(v instanceof Map)) return "cast must be {characters, things}";
        Map<String, Object> c = U.map(v);
        for (String k : c.keySet()) if (!List.of("characters", "things", "layers").contains(k)) return "cast: unknown part '" + k + "'";
        if (c.get("layers") != null) {   // (2026-12-02) the big text's and captions' place in the Layers' order
            if (!(c.get("layers") instanceof Map)) return "cast.layers is {text?, captions?, watermark?}";
            for (var e : U.map(c.get("layers")).entrySet()) {
                if (!TEXT_LAYERS.contains(e.getKey()) && !e.getKey().equals("watermark")) return "cast.layers: only text and captions, and watermark";
                String bad = e.getKey().equals("watermark") ? watermarkLayerError(e.getValue()) : textLayerError(e.getKey(), e.getValue());
                if (bad != null) return "cast." + bad;
            }
        }
        if (c.get("characters") != null) {
            if (!(c.get("characters") instanceof List) || U.list(c.get("characters")).size() > MAX_CHARS) return "cast.characters is a list of 0 to " + MAX_CHARS;
            for (Object o : U.list(c.get("characters"))) {
                Map<String, Object> x = U.map(o);
                if (x.containsKey("flip")) return "a character's flip is replaced by faces (2026-12-03): \"left\", \"right\" or \"as drawn\", which way it looks on screen, whatever its place in the cast (nothing is turned by itself any more)";
                for (String k : x.keySet()) if (!List.of("x", "lift", "size", "faces", "talks", "delay", "block", "settings", "moves", "enter", "exit", "path", "rotate", "opacity", "z", "actions", "overlap_ok", "hide", "pose").contains(k)) return "a character has x, lift, size, faces, talks, delay, block, settings, moves, hide, actions, overlap_ok, enter, exit, path, rotate, opacity and z";
                String badLook = placeError(x, true, "lift");
                if (badLook != null) return "a character's " + badLook;
                String badMotion = motionError(x);
                if (badMotion != null) return badMotion;
                if (x.get("settings") != null && !(x.get("settings") instanceof Map)) return "a character's settings are {setting: value} for its Characters block";
                if (x.get("settings") != null) { String bad = kindValuesError("character", U.map(x.get("settings"))); if (bad != null) return "a character's " + bad; }
                if (x.get("moves") != null) {
                    if (!(x.get("moves") instanceof List) || U.list(x.get("moves")).size() > 6) return "a character's moves are a list of at most 6 movement ids";
                    for (Object m : U.list(x.get("moves"))) { Map<String, Object> mv = Movements.get(String.valueOf(m)); if (mv == null || U.truthy(mv, "action")) return "no movement '" + m + "' (made of steps) in Catalog → Templates → Movements"; }
                }
                if (x.get("pose") != null) { String badP = Poses.pickError(x.get("pose"), null); if (badP != null) return "a character's " + badP; }   // (2026-12-09) held angles from Catalog → Templates → Poses
                if (!inRange(x.get("delay"), 0, 30)) return "a character's delay is 0–30 s";
                String badFaces = Facing.error(x.get("faces"));
                if (badFaces != null) return "a character's " + badFaces;
                if (x.get("talks") != null && !(x.get("talks") instanceof Boolean)) return "a character's talks is true or false (its mouth moves with the words)";
                if (U.truthy(x, "block")) { Map<String, Object> b = block(U.str(x, "block")); if (b == null || !U.str(b, "kind").equals("character")) return "a character's block is a Characters block"; }
            }
        }
        if (c.get("things") != null) {
            Map<String, Object> t = U.map(c.get("things"));
            for (String k : t.keySet()) if (!List.of("size", "max", "items", "count").contains(k)) return "cast.things has size, max, count and items";
            if (!inRange(t.get("count"), 0, MAX_THINGS)) return "cast.things.count is 0 to " + MAX_THINGS;
            if (!inRange(t.get("size"), 25, 300) || !inRange(t.get("max"), 0, MAX_THINGS)) return "things' size is 25–300 (%), max 0–" + MAX_THINGS;
            if (t.get("items") != null) {   // each thing on its own: where, how big, how it moves, when it comes in
                if (!(t.get("items") instanceof List) || U.list(t.get("items")).size() > MAX_THINGS) return "cast.things.items is a list of at most " + MAX_THINGS;
                for (Object o : U.list(t.get("items"))) {
                    Map<String, Object> x = U.map(o);
                    if (x.containsKey("flip")) return "a thing's flip is replaced by faces (2026-12-03): \"left\", \"right\" or \"as drawn\"";
                    String badTf = Facing.error(x.get("faces"));
                    if (badTf != null) return "a thing's " + badTf;
                    for (String k : x.keySet()) if (!List.of("x", "y", "size", "move", "delay", "enter", "exit", "path", "faces", "rotate", "opacity", "z", "settings", "actions", "overlap_ok", "hide").contains(k)) return "a thing has x, y, size, move, delay, actions, overlap_ok, hide, enter, exit, path, faces, rotate, opacity, z and settings";
                    String badLook = placeError(x, false, "y");
                    if (badLook != null) return "a thing's " + badLook;
                    if (x.get("settings") != null) {   // its own Things-block settings: how it comes in, how much it moves, its backing, how it plays
                        if (!(x.get("settings") instanceof Map)) return "a thing's settings are {enter, amount, backing, backing_colour, plays}";
                        for (String sk : U.map(x.get("settings")).keySet()) if (!List.of("enter", "amount", "backing", "backing_colour", "plays").contains(sk)) return "a thing's own settings are enter, amount, backing, backing_colour and plays";
                        String bad = kindValuesError("things", U.map(x.get("settings")));   // code review 2026-12-02 #2: values too (a colour is #rrggbb)
                        if (bad != null) return "a thing's " + bad;
                    }
                    String badMotion = motionError(x);
                    if (badMotion != null) return badMotion;
                    if (!inRange(x.get("delay"), 0, 30)) return "a thing's delay is 0–30 s";
                    if (x.get("move") != null && !List.of("still", "float", "sway", "wiggle", "breathe", "spin", "tilt", "pulse").contains(U.str(x, "move"))) return "a thing's move is still, float, sway, wiggle, breathe, spin, tilt or pulse";
                }
            }
        }
        return null;
    }
    /** How many characters and things a template or a scene may have (2026-11-30: "any number"; these keep a frame drawable). */
    static final int MAX_CHARS = 20, MAX_THINGS = 30, MAX_ACTIONS = 6;
    static final List<String> ENTERS = List.of("block", "none", "fade", "pop", "zoom", "from-left", "from-right", "from-top", "from-bottom", "spin", "bounce", "flip", "blur", "swing", "grow", "wipe");
    static final List<String> EXITS = List.of("none", "fade", "shrink", "to-left", "to-right", "to-top", "to-bottom", "spin", "flip", "blur", "fall", "pop-out", "wipe");
    static final List<String> EASES = List.of("linear", "springy", "gentle", "snappy");
    /** Where a character or thing ends up (a template's cast member, or a scene's layer), one set of ranges for both:
     *  x across -150–250 % (2026-12-01: wide enough for a big picture to start and end fully off screen); y a character's
     *  raised -30–60 % (its lift), a thing's down -150–250 %; size a character's
     *  height 5–150 %, a thing's width 2–150 %; rotate -180–180°; opacity 5–100 %; z 0–99 (front is higher). */
    static final double[] PLACE_X = {-150, 250}, LIFT = {-30, 60}, DOWN = {-150, 250}, CHAR_SIZE = {5, 150}, THING_SIZE = {2, 150};
    /** A path's points, in % of the frame (2026-12-01: off screen too, so a chariot as wide as the frame comes in from fully outside). */
    static final double[] PATH_XY = {-150, 250};
    static String placeError(Map<String, Object> x, boolean character, String yKey) {
        for (String k : List.of("x", yKey, "size", "rotate", "opacity", "z")) if (x.get(k) != null && !(x.get(k) instanceof Number)) return k + " must be a number";
        double[] y = character ? LIFT : DOWN, size = character ? CHAR_SIZE : THING_SIZE;
        if (!inRange(x.get("x"), PLACE_X[0], PLACE_X[1]) || !inRange(x.get(yKey), y[0], y[1]) || !inRange(x.get("size"), size[0], size[1]))
            return "x is " + (long) PLACE_X[0] + "–" + (long) PLACE_X[1] + " %, " + yKey + " " + (long) y[0] + "–" + (long) y[1] + " %, size " + (long) size[0] + "–" + (long) size[1] + " %";
        return inRange(x.get("rotate"), -180, 180) && inRange(x.get("opacity"), 5, 100) && inRange(x.get("z"), 0, 99) ? null : "rotate is -180–180, opacity 5–100, z 0–99";
    }
    /** How a cast member comes in (enter: {style, duration?}), goes out (exit: {style, at?: seconds before the end,
     *  duration?}) and moves across the frame (path: {points: [{x, y}] 2–8, duration, mode: once | loop | pingpong, start?});
     *  each may carry moves: [movement ids] done only during it. */
    static String motionError(Map<String, Object> x) {
        if (x.get("overlap_ok") != null && !(x.get("overlap_ok") instanceof Boolean)) return "overlap_ok is true or false (it may overlap others: meant)";
        if (x.get("hide") != null) {   // (2026-12-01) parts of its picture hidden in this place (a rider's legs inside a chariot)
            if (!(x.get("hide") instanceof List) || U.list(x.get("hide")).size() > 40) return "hide is a list of at most 40 of its picture's parts (leg-l, shin-r, held…)";
            for (Object o : U.list(x.get("hide"))) if (!String.valueOf(o).matches(Movements.PART_RE)) return "hide names its picture's parts (leg-l, shin-r, held…), not '" + o + "'";
        }
        if (x.get("enter") != null) {
            Map<String, Object> e = U.map(x.get("enter"));
            if (!(x.get("enter") instanceof Map) || !ENTERS.contains(U.str(e, "style")) || !inRange(e.get("duration"), 0.1, 10)) return "enter is {style: " + String.join(" | ", ENTERS) + ", duration?: 0.1–10 s}";
        }
        if (x.get("exit") != null) {
            Map<String, Object> e = U.map(x.get("exit"));
            if (!(x.get("exit") instanceof Map) || !EXITS.contains(U.str(e, "style")) || !inRange(e.get("duration"), 0.1, 10) || !inRange(e.get("at"), 0, 60)) return "exit is {style: " + String.join(" | ", EXITS) + ", at?: seconds before the end, duration?}";
        }
        if (x.get("path") != null) {
            Map<String, Object> p = U.map(x.get("path"));
            if (!(x.get("path") instanceof Map)) return "path is {points, duration, mode}";
            List<Object> pts = U.list(p.get("points"));
            if (pts.size() < 2 || pts.size() > 8) return "a path has 2 to 8 points";
            for (Object o : pts) { Map<String, Object> q = U.map(o); if (!(q.get("x") instanceof Number) || !(q.get("y") instanceof Number) || !inRange(q.get("x"), PATH_XY[0], PATH_XY[1]) || !inRange(q.get("y"), PATH_XY[0], PATH_XY[1])) return "a path's points are {x, y} in % of the frame, each " + (long) PATH_XY[0] + "–" + (long) PATH_XY[1] + " (off screen is fine)"; }
            if (!(p.get("duration") instanceof Number) || !inRange(p.get("duration"), 0.5, 60)) return "a path's duration is 0.5–60 s";
            if (p.get("mode") != null && !List.of("once", "loop", "pingpong").contains(U.str(p, "mode"))) return "a path's mode is once, loop or pingpong";
            if (!inRange(p.get("start"), 0, 60)) return "a path's start is 0–60 s";
        }
        if (x.get("actions") != null) {   // movements played once at a moment of the scene (2026-12-01): [{move, when, offset?}]
            if (!(x.get("actions") instanceof List) || U.list(x.get("actions")).size() > MAX_ACTIONS) return "actions is a list of at most " + MAX_ACTIONS + " {move, when, offset?}";
            for (Object o : U.list(x.get("actions"))) {
                if (!(o instanceof Map)) return "each action is {move, when, offset?}";
                Map<String, Object> a = U.map(o);
                for (String k : a.keySet()) if (!List.of("move", "when", "offset").contains(k)) return "an action has move, when and offset";
                Map<String, Object> mv = Movements.get(U.str(a, "move"));
                if (mv == null || U.truthy(mv, "action")) return "an action's move is a movement (made of steps) from Catalog → Templates → Movements, not '" + U.str(a, "move") + "'";
                if (!SFX_WHEN.matcher(U.str(a, "when")).matches() && !U.str(a, "when").matches("prev:(start|end)")) return "an action's when is a moment like a sound's (start, end, text, word:<n>, in:characters.<n>, action:characters.<n>.<k>, actionend:characters.<n>.<k>…) or prev:start|prev:end (its previous action's)";
                if (a.get("offset") != null && (!(a.get("offset") instanceof Number) || !inRange(a.get("offset"), -5, 30))) return "an action's offset is -5–30 s";
            }
        }
        for (String ph : List.of("enter", "exit", "path")) {   // movements done only while it comes in, goes out or moves across
            if (!(x.get(ph) instanceof Map)) continue;
            Map<String, Object> pm = U.map(x.get(ph));
            if (pm.get("ease") != null && !EASES.contains(U.str(pm, "ease"))) return ph + ".ease is linear, springy, gentle or snappy";
            if (pm.get("face") != null && !(pm.get("face") instanceof Boolean)) return ph + ".face is true or false";
            Object ms = U.map(x.get(ph)).get("moves");
            if (ms == null) continue;
            if (!(ms instanceof List) || U.list(ms).size() > 4) return ph + ".moves is a list of up to 4 movement ids";
            for (Object m : U.list(ms)) { Map<String, Object> mv = Movements.get(String.valueOf(m)); if (mv == null || U.truthy(mv, "action")) return "no movement '" + m + "' (made of steps) in Catalog → Templates → Movements"; }
        }
        return null;
    }
    static boolean inRange(Object v, double lo, double hi) { return v == null || (v instanceof Number n && n.doubleValue() >= lo && n.doubleValue() <= hi); }

    /** needs_own: {characters?: 0–3, place?, text?: required | optional | none}; null when fine. */
    static String needsOwnError(Object v) {
        if (v == null) return null;
        if (!(v instanceof Map)) return "needs_own must be {characters, place, text}";
        Map<String, Object> m = U.map(v);
        for (String k : m.keySet()) if (!List.of("characters", "place", "text").contains(k)) return "needs_own: unknown part '" + k + "'";
        if (m.get("characters") != null && (!(m.get("characters") instanceof Number n) || n.doubleValue() < 0 || n.doubleValue() > MAX_CHARS || n.doubleValue() != Math.floor(n.doubleValue()))) return "needs_own.characters is 0 to " + MAX_CHARS;
        for (String k : List.of("place", "text")) if (m.get(k) != null && !List.of("required", "optional", "none").contains(U.str(m, k))) return "needs_own." + k + " is required, optional or none";
        return null;
    }

    /** What's missing for a scene to be made with its template ("needs 2 characters, has 1"…); empty when it's fine. */
    static List<Object> check(Map<String, Object> reel, Map<String, Object> clip, String templateId) {
        List<Object> out = new ArrayList<>();
        if (templateId == null || templateId.isEmpty()) return out;
        Map<String, Object> t = rawTemplate(templateId);
        if (t == null) { out.add("its template isn't there any more"); return out; }
        Map<String, Object> n = needs(forScene(t, clip));
        int chars = 0, places = 0;
        List<String> noPic = new ArrayList<>();
        Map<String, Object> pics = U.map(clip.get("images"));   // the scene's own pictures take the place of the story's
        boolean ownChars = !U.list(pics.get("characters")).isEmpty(), ownPlace = U.truthy(pics, "place") || U.truthy(U.map(clip.get("bg")), "same");   // the scene before's background counts
        for (Object o : U.list(clip.get("image_refs"))) {
            Map<String, Object> x = Story.item(reel, String.valueOf(o));
            if (x == null) continue;
            String kind = U.str(x, "kind");
            if ((kind.equals("character") && ownChars) || (kind.equals("place") && ownPlace)) continue;
            if (kind.equals("character")) chars++;
            if (kind.equals("place")) places++;
            if (!U.truthy(x, "image") && !kind.equals("thing")) noPic.add(U.str(x, "name"));
        }
        chars += U.list(pics.get("characters")).size();
        if (ownPlace) places++;
        List<Object> own = new ArrayList<>(U.list(pics.get("characters")));   // its own cards that have no picture yet
        if (ownPlace) own.add(U.str(pics, "place"));
        for (Object o : own) {
            Map<String, Object> x = Story.item(reel, String.valueOf(o));
            if (x != null && !U.truthy(x, "image") && !noPic.contains(U.str(x, "name"))) noPic.add(U.str(x, "name"));
        }
        long need = (long) U.num(n, "characters");
        if (chars < need) out.add("needs " + need + " character" + (need == 1 ? "" : "s") + ", has " + chars);
        else if (chars > need) out.add(need == 0 ? "shows no characters (" + chars + " ticked)" : "shows only " + need + " character" + (need == 1 ? "" : "s") + " (" + chars + " ticked)");
        if (U.str(n, "place").equals("required") && places == 0) out.add("needs a place");
        if (U.str(n, "text").equals("required") && U.str(clip, "on_screen_text").isBlank()) out.add("needs on-screen text");
        for (String nm : noPic) out.add(nm + " has no picture yet");
        return out;
    }

    /** The template with a scene's own blocks in place of some of its slots. */
    static Map<String, Object> withOverrides(Map<String, Object> t, Map<String, Object> overrides) {
        if (overrides.isEmpty()) return t;
        Map<String, Object> o = new LinkedHashMap<>(t), slots = new LinkedHashMap<>(U.map(t.get("slots")));
        slots.putAll(overrides);
        o.put("slots", slots);
        return o;
    }

    // ------------------------------------------------------------ instructions: what to make, exactly
    /** A block's instruction with its values filled in ({key} → value; a picture or track id → its name too). */
    static String fill(Map<String, Object> blk, Map<String, Object> values) {
        String text = U.str(blk, "instruction");
        for (Map<String, Object> s : U.maps(blk.get("settings"))) {
            String k = U.str(s, "key");
            Object v = values.containsKey(k) ? values.get(k) : s.get("default");
            String shown = v == null ? "" : String.valueOf(v);
            if (v instanceof Double d && d == Math.floor(d)) shown = String.valueOf(d.longValue());
            if (U.str(s, "type").equals("image")) shown = shown.isEmpty() ? "(none: use the place)" : shown + " (" + U.str(Store.IMAGES.getOrDefault(shown, U.obj()), "name") + ")";
            if (U.str(s, "type").equals("audio")) shown = shown.isEmpty() ? "(none: choose by mood)" : shown + " (" + U.str(Store.AUDIO.getOrDefault(shown, U.obj()), "name") + ")";
            if (U.str(s, "type").equals("font")) for (String[] f : Fonts.ALL) if (f[0].equals(shown)) shown = f[1];
            text = text.replace("{" + k + "}", shown);
        }
        return text;
    }

    /** Each slot of a template (with a scene's own blocks and tweaks): its block, the values that apply and the filled
     *  instruction. Values: the block's own, then the template's settings, then the scene's tweaks. */
    static Map<String, Object> slotsSpec(Map<String, Object> t, Map<String, Object> overrides, Map<String, Object> tweaks) {
        Map<String, Object> slots = U.map(withOverrides(t, overrides).get("slots")), out = new LinkedHashMap<>();
        for (String k : SLOTS) {
            Map<String, Object> b = block(U.str(slots, k));
            if (b == null) continue;
            Map<String, Object> values = new LinkedHashMap<>();
            for (Map<String, Object> s : U.maps(b.get("settings"))) values.put(U.str(s, "key"), s.get("default"));
            if (!overrides.containsKey(k)) values.putAll(U.map(U.map(t.get("settings")).get(k)));   // the template's own settings (for its own block)
            values.putAll(U.map(tweaks.get(k)));
            out.put(k, U.obj("block", U.str(b, "id"), "name", U.str(b, "name"), "motion", U.str(b, "motion"), "values", values, "instruction", fill(b, values)));
        }
        return out;
    }

    static String specText(Map<String, Object> slots) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Object> e : slots.entrySet()) sb.append(U.str(U.map(e.getValue()), "instruction")).append('\n');
        return sb.toString().strip();
    }

    /** Everything a renderer or a model needs to make one scene with its template: the frame, the scene's words and
     *  story items (with their pictures), each slot's block, values and instruction, and one text of instructions. */
    static Map<String, Object> sceneSpec(Map<String, Object> reel, Map<String, Object> clip) {
        Map<String, Object> video = Scenes.effective(Model.project(reel), reel);
        String tid = U.truthy(clip, "template") ? U.str(clip, "template") : U.str(video, "template");
        Map<String, Object> t = tid.isEmpty() ? null : rawTemplate(tid);
        boolean wide = "landscape".equals(Model.projectFormat(Model.project(reel)));
        Map<String, Object> scene = U.obj("visual", U.str(clip, "prompt"), "narration", U.str(clip, "narration"), "on_screen_text", U.str(clip, "on_screen_text"),
                "length_hint", clip.get("length"), "camera_words", U.str(clip, "camera"), "language", video.get("language"), "voice", video.get("voice"), "subtitles", video.get("subtitles"));
        for (String kind : Story.KINDS) {
            List<Object> xs = new ArrayList<>();
            for (Object o : U.list(clip.get("image_refs"))) {
                Map<String, Object> x = Story.item(reel, String.valueOf(o));
                if (x != null && U.str(x, "kind").equals(kind))
                    xs.add(U.obj("name", U.str(x, "name"), "notes", U.str(x, "notes"), "picture", U.truthy(x, "image") ? "user-data/" + U.str(x, "image") : ""));
            }
            List<Object> own = kind.equals("place") ? (U.truthy(clip, "images") && U.truthy(U.map(clip.get("images")), "place") ? List.of(U.map(clip.get("images")).get("place")) : List.of())
                    : U.list(U.map(clip.get("images")).get(kind + "s"));
            if (!own.isEmpty()) {   // the scene's own pictures (from your images) instead of the story's
                xs.clear();
                for (Object id : own) { Map<String, Object> img = Cards.picture(reel, String.valueOf(id)); if (img != null) xs.add(U.obj("name", U.str(img, "name"), "notes", "", "picture", U.truthy(img, "file") ? "user-data/" + U.str(img, "file") : "")); }
            }
            scene.put(kind + "s", xs);
        }
        Map<String, Object> out = U.obj("frame", U.obj("width", wide ? 1920 : 1080, "height", wide ? 1080 : 1920, "fps", 30), "scene", scene);
        if (t == null) { out.put("template", null); out.put("instructions", "No template: make this scene from its visual description."); return out; }
        Map<String, Object> slots = slotsSpec(t, U.map(clip.get("overrides")), U.map(clip.get("template_settings")));
        out.put("template", U.obj("id", tid, "name", U.str(t, "name")));
        Map<String, Object> ts0 = forScene(t, clip);
        out.put("needs", needs(ts0));
        if (U.truthy(t, "instructions_own")) out.put("template_notes", U.str(t, "instructions_own"));   // the owner's words about the template
        if (ts0.get("cast") != null) out.put("cast", ts0.get("cast"));   // who stands where, and how each moves (the scene's own, else the template's)
        if (ts0.get("sfx") != null) out.put("sfx", ts0.get("sfx"));   // its sound effects, pinned to moments
        List<Object> els = elementsSpec(ts0.get("elements"));
        if (!els.isEmpty()) out.put("elements", els);   // things moving in its background: birds, stars, the sun…
        if (clip.get("sfx_times") != null) out.put("sfx_times", clip.get("sfx_times"));   // … and when each plays (seconds into the scene, worked out by the page)
        out.put("slots", slots);
        out.put("check", check(reel, clip, tid));
        out.put("instructions", "Make a " + (wide ? "1920×1080" : "1080×1920") + " scene, 30 fps, as long as its narration (or " + (clip.get("length") == null ? "about 5" : U.str(clip, "length")) + " s). "
                + "Pictures come from the scene's characters, places and things; text from its on-screen text and narration.\n" + (specText(slots) + "\n" + elementsText(els)).strip());
        return out;
    }

    /** Why a scene's own pictures can't be used, or null: {place?: image id, characters?: [ids] (at most MAX_CHARS), things?: [ids] (at most MAX_THINGS; more than a Things block shows are spread out),
     *  thing_sizes?: [% for each thing, 50 to 200; 100 = as the template says], morphs?, layers?}. */
    static String picturesError(Object v) { return picturesError(v, null); }

    /** As above; with a video, a picture may also be one of its (or its project's) cards: character, place or thing. */
    static String picturesError(Object v, Map<String, Object> reel) {
        if (v == null) return null;
        if (!(v instanceof Map)) return "images must be {place, characters, things}";
        Map<String, Object> m = U.map(v);
        for (String k : m.keySet()) if (!List.of("place", "characters", "things", "thing_sizes", "morphs", "layers", "variants").contains(k)) return "unknown part '" + k + "' (place, characters, things, thing_sizes, morphs, layers or variants)";
        String badMorph = morphsError(m.get("morphs"));
        if (badMorph != null) return badMorph;
        String badLayers = layersError(m.get("layers"));
        if (badLayers != null) return badLayers;
        if (m.get("thing_sizes") != null) {
            if (!(m.get("thing_sizes") instanceof List<?> sz) || sz.size() > MAX_THINGS) return "thing_sizes must be a list of at most " + MAX_THINGS + " sizes";
            for (Object o : sz) if (!(o instanceof Number n) || n.doubleValue() < 50 || n.doubleValue() > 200) return "each thing size is 50 to 200 (%)";
        }
        if (reel != null) {   // (2026-12-01) only the video's or its project's own pictures
            List<String> all = new ArrayList<>();
            if (U.truthy(m, "place")) all.add(U.str(m, "place"));
            for (String k : List.of("characters", "things")) if (m.get(k) instanceof List) for (Object o : U.list(m.get(k))) all.add(String.valueOf(o));
            for (String id : all) if (!Cards.ownPicture(reel, id)) return "'" + id + "' isn't one of this video's or its project's images (add it to the video's Images first: POST /api/reels/<id>/images {kind, name}, then POST /api/reels/<id>/images/<card id>/image?from_image=<image id>)";
        }
        if (U.truthy(m, "place") && Cards.picture(reel, U.str(m, "place")) == null) return "no image or card '" + U.str(m, "place") + "'";
        String badVar = Variants.sceneError(m, reel);   // (2026-12-03) the variant each picture shows, and when it changes
        if (badVar != null) return badVar;
        for (String k : List.of("characters", "things")) {
            if (m.get(k) != null && !(m.get(k) instanceof List)) return k + " must be a list of image ids";
            List<Object> ids = U.list(m.get(k));
            int most = k.equals("characters") ? MAX_CHARS : MAX_THINGS;   // more than the template shows are spread out as best fits
            if (ids.size() > most) return "at most " + most + " " + k;
            for (Object id : ids) if (Cards.picture(reel, String.valueOf(id)) == null) return "no image or card '" + id + "'";
        }
        return null;
    }

    /** A morph's settings: [min, max] for each number; tint is a colour, flip true or false, preset a name. */
    static final Map<String, double[]> MORPH = Map.of("brightness", new double[]{-80, 80}, "blur", new double[]{0, 20}, "saturation", new double[]{-100, 100},
            "contrast", new double[]{-60, 60}, "grayscale", new double[]{0, 100}, "tint_amount", new double[]{0, 100}, "vignette", new double[]{0, 100},
            "focus_x", new double[]{0, 100}, "focus_y", new double[]{0, 100});

    /** Why a scene's pictures' morphs can't be used, or null: {"place" | "characters.<0-2>" | "things.<0-9>": {brightness,
     *  blur, saturation, contrast, grayscale, tint: "#rrggbb", tint_amount, vignette, focus_x, focus_y, flip, preset}}. */
    static String morphsError(Object v) {
        if (v == null) return null;
        if (!(v instanceof Map)) return "morphs must be {place | characters.<n> | things.<n>: {brightness, blur, …}}";
        for (var e : U.map(v).entrySet()) {
            if (!e.getKey().matches("place|characters\\.\\d{1,2}|things\\.\\d{1,2}")) return "morphs: no picture '" + e.getKey() + "' (place, characters.<n>, things.<n>)";
            if (e.getValue() == null) continue;
            if (!(e.getValue() instanceof Map)) return "morphs → " + e.getKey() + " must be an object";
            for (var f : U.map(e.getValue()).entrySet()) {
                String k = f.getKey();
                Object x = f.getValue();
                if (MORPH.containsKey(k)) {
                    double[] r = MORPH.get(k);
                    if (!(x instanceof Number n) || n.doubleValue() < r[0] || n.doubleValue() > r[1]) return "morphs → " + e.getKey() + " → " + k + " must be " + (long) r[0] + " to " + (long) r[1];
                } else if (k.equals("tint")) { if (!(x instanceof String s) || !s.matches("#[0-9a-fA-F]{6}")) return "morphs → tint must be a colour like #4a6cf7"; }
                else if (k.equals("flip")) { if (!(x instanceof Boolean)) return "morphs → flip must be true or false"; }
                else if (k.equals("preset")) { if (!(x instanceof String s) || s.length() > 20) return "morphs → preset must be a short name"; }
                else return "morphs: unknown setting '" + k + "' (brightness, blur, saturation, contrast, grayscale, tint, tint_amount, vignette, focus_x, focus_y, flip, preset)";
            }
        }
        return null;
    }

    /** A scene's layers (its Layers tab): {"characters.<n>" | "things.<n>": {x?: -150–250 %, y?: % (a character's is how far
     *  it's raised, -30–60; a thing's how far down, -150–250), size?: % (a character's height 5–150, a thing's width 2–150),
     *  rotate?: -180–180°, opacity?: 5–100 %, z?: 0–99 (higher is in front), hide?, overlap_ok?, carry? (characters)}};
     *  null when fine. static/video-format.json says the same (a test compares them). */
    /** (2026-12-02) The big text and the captions also have a place in the Layers: {x?, y?: their centre, 0–100 %; z?: 0–99; hide?}. */
    static final List<String> TEXT_LAYERS = List.of("text", "captions");
    static String textLayerError(String k, Object v) {
        if (!(v instanceof Map)) return "layers → " + k + " must be an object";
        Map<String, Object> x = U.map(v);
        for (String f : x.keySet()) if (!List.of("x", "y", "z", "hide").contains(f)) return "layers → " + k + ": only x, y (its centre, 0–100 % across and down), z (0–99, higher is in front) and hide";
        if (x.get("z") != null && (!(x.get("z") instanceof Number) || !inRange(x.get("z"), 0, 99))) return "layers → " + k + " → z is 0–99";
        for (String f : List.of("x", "y")) if (x.get(f) != null && (!(x.get(f) instanceof Number) || !inRange(x.get(f), 0, 100))) return "layers → " + k + " → " + f + " is 0–100 (%)";   // (2026-12-02) moved on the screen
        if (x.get("hide") != null && !(x.get("hide") instanceof Boolean)) return "layers → " + k + " → hide is true or false";
        return null;
    }
    /** (2026-12-04) A template's watermark layer: {x?, y?: centre, 0–100 %; size?: 1–100 %; opacity?: 0–100; z?: 0–99; hide?}. */
    static String watermarkLayerError(Object v) {
        if (!(v instanceof Map)) return "layers → watermark must be an object";
        Map<String, Object> x = U.map(v);
        for (String f : x.keySet()) if (!List.of("x", "y", "size", "opacity", "z", "hide").contains(f)) return "layers → watermark: only x, y, size, opacity, z and hide";
        for (String[] r : new String[][]{{"x", "0", "100"}, {"y", "0", "100"}, {"size", "1", "100"}, {"opacity", "0", "100"}, {"z", "0", "99"}})
            if (x.get(r[0]) != null && (!(x.get(r[0]) instanceof Number) || !inRange(x.get(r[0]), Double.parseDouble(r[1]), Double.parseDouble(r[2])))) return "layers → watermark → " + r[0] + " is " + r[1] + " to " + r[2];
        if (x.get("hide") != null && !(x.get("hide") instanceof Boolean)) return "layers → watermark → hide is true or false";
        return null;
    }
    static String layersError(Object v) {
        if (v == null) return null;
        if (!(v instanceof Map)) return "layers must be {characters.<n> | things.<n>: {x, y, size, rotate, opacity, z, hide}}";
        for (var e : U.map(v).entrySet()) {
            String k = e.getKey();
            boolean ch = k.startsWith("characters.");
            if (TEXT_LAYERS.contains(k)) { String bad = textLayerError(k, e.getValue()); if (bad != null) return bad; continue; }
            if (!k.matches("(characters|things)\\.\\d{1,2}")) return "layers: no picture '" + k + "' (characters.<n>, things.<n>, text or captions)";
            if (!(e.getValue() instanceof Map)) return "layers → " + k + " must be an object";
            Map<String, Object> x = U.map(e.getValue());
            for (String f : x.keySet()) if (!List.of("x", "y", "size", "rotate", "opacity", "z", "hide", "overlap_ok", "carry", "faces", "talks").contains(f)) return "layers → " + k + ": unknown setting '" + f + "' (x, y, size, rotate, opacity, z, hide, overlap_ok, carry, faces, talks)";
            String badFaces = Facing.error(x.get("faces"));   // (2026-12-03) which way it looks in this scene
            if (badFaces != null) return "layers → " + k + ": " + badFaces;
            if (x.get("talks") != null && (!ch || !(x.get("talks") instanceof Boolean))) return "layers → " + k + ": talks is true or false, for a character";
            // a character's loops across a cut (2026-12-01): go on from the scene before when the place does (place,
            // the default), at any cut (any), or start fresh (never)
            if (x.get("carry") != null && (!k.startsWith("characters.") || !List.of("place", "any", "never").contains(U.str(x, "carry")))) return "layers → " + k + ": carry is place, any or never (a character's loops going on from the scene before)";
            if (x.get("overlap_ok") != null && !(x.get("overlap_ok") instanceof Boolean)) return "layers → " + k + ": overlap_ok is true or false (it may overlap others: meant)";
            String bad = placeError(x, ch, "y");
            if (bad != null) return "layers → " + k + ": " + bad;
            if (x.get("hide") != null && !(x.get("hide") instanceof Boolean)) return "layers → " + k + " → hide is true or false";
        }
        return null;
    }

    /** The pictures as kept: empty parts left out. */
    static Map<String, Object> cleanPictures(Object v) {
        Map<String, Object> m = U.map(v), out = new LinkedHashMap<>();
        if (U.truthy(m, "place")) out.put("place", U.str(m, "place"));
        for (String k : List.of("characters", "things")) if (!U.list(m.get(k)).isEmpty()) out.put(k, new ArrayList<>(U.list(m.get(k))));
        List<Object> sz = new ArrayList<>();
        for (Object o : U.list(m.get("thing_sizes"))) sz.add(Math.round(((Number) o).doubleValue()));
        if (sz.stream().anyMatch(x -> ((Number) x).longValue() != 100)) out.put("thing_sizes", sz);   // all 100 = as the template says
        Map<String, Object> mo = new LinkedHashMap<>();   // each picture's morph (empty ones left out)
        for (var e : U.map(m.get("morphs")).entrySet()) if (e.getValue() instanceof Map<?, ?> x && !x.isEmpty()) mo.put(e.getKey(), e.getValue());
        if (!mo.isEmpty()) out.put("morphs", mo);
        Map<String, Object> ly = new LinkedHashMap<>();   // each picture's layer (empty ones left out)
        for (var e : U.map(m.get("layers")).entrySet()) if (e.getValue() instanceof Map<?, ?> x && !x.isEmpty()) ly.put(e.getKey(), e.getValue());
        if (!ly.isEmpty()) out.put("layers", ly);
        Map<String, Object> va = new LinkedHashMap<>();   // (2026-12-03) each picture's variant and its changes (empty ones left out)
        for (var e : U.map(m.get("variants")).entrySet()) if (e.getValue() instanceof Map<?, ?> x && !x.isEmpty()) va.put(e.getKey(), e.getValue());
        if (!va.isEmpty()) out.put("variants", va);
        return out;
    }

    /** A scene's own settings for its template's parts ({slot: {key: value}}), checked against the blocks it will use. */
    static String tweaksError(Map<String, Object> reel, Map<String, Object> clip, Map<String, Object> body) {
        if (!body.containsKey("template_settings") || body.get("template_settings") == null) return null;
        if (!(body.get("template_settings") instanceof Map)) return "template_settings must be {slot: {setting: value}}";
        Map<String, Object> video = Scenes.effective(Model.project(reel), reel);
        String tid = body.containsKey("template") ? String.valueOf(resolve(body.get("template"))) : U.truthy(clip, "template") ? U.str(clip, "template") : U.str(video, "template");
        Map<String, Object> t = rawTemplate(tid);
        if (t == null) return "Pick a template for this scene (or its video) before changing its settings.";
        Map<String, Object> ov = new LinkedHashMap<>(U.map(clip.get("overrides")));
        if (body.containsKey("overrides")) { ov.clear(); for (Map.Entry<String, Object> e : U.map(body.get("overrides")).entrySet()) { String b = resolveBlock(e.getKey(), e.getValue()); if (b != null) ov.put(e.getKey(), b); } }
        Map<String, Object> slots = U.map(withOverrides(t, ov).get("slots"));
        for (Map.Entry<String, Object> e : U.map(body.get("template_settings")).entrySet()) {
            if (!SLOTS.contains(e.getKey())) return "template_settings: no slot " + e.getKey();
            String bad = valuesError(block(U.str(slots, e.getKey())), U.map(e.getValue()));
            if (bad == null) bad = ownImagesError(reel, block(U.str(slots, e.getKey())), U.map(e.getValue()));
            if (bad != null) return bad;
        }
        return null;
    }

    /** A scene's picture settings (a background block's picture…) only name the video's or its project's own pictures, as
     *  its Images do (code review 2026-12-02 #21: this was a way round that rule). Templates themselves aren't held to it. */
    static String ownImagesError(Map<String, Object> reel, Map<String, Object> blk, Map<String, Object> values) {
        for (Map<String, Object> st : U.maps(blk.get("settings"))) {
            if (!"image".equals(U.str(st, "type"))) continue;
            String v = U.str(values, U.str(st, "key"));
            if (!v.isEmpty() && !Cards.ownPicture(reel, v))
                return U.str(blk, "name") + " → " + U.str(st, "key") + ": “" + U.str(Store.IMAGES.get(v), "name") + "” isn't one of this video's or its project's images (add it to the video's images first)";
        }
        return null;
    }

    /** A cast member's own settings (code review 2026-12-02 #2): each value checked against the first block of that
     *  kind that has the setting (Characters blocks for a character, Things blocks for a thing), so a colour is #rrggbb
     *  and numbers stay in range, as on the template itself. */
    static String kindValuesError(String kind, Map<String, Object> values) {
        for (Map.Entry<String, Object> e : values.entrySet()) {
            Map<String, Object> found = null;
            for (Object o : allBlocks()) {
                Map<String, Object> b = U.map(o);
                if (!U.str(b, "kind").equals(kind)) continue;
                for (Map<String, Object> st : U.maps(b.get("settings"))) if (U.str(st, "key").equals(e.getKey())) { found = b; break; }
                if (found != null) break;
            }
            if (found == null) return "setting '" + e.getKey() + "' isn't one of its block's";
            String bad = valuesError(found, Map.of(e.getKey(), e.getValue() == null ? "" : e.getValue()));
            if (bad != null) return bad;
        }
        return null;
    }

    // ------------------------------------------------------------ checks for settings
    /** Checks values against a block's settings; the problem, or null. */
    static String valuesError(Map<String, Object> blk, Map<String, Object> values) {
        Map<String, Map<String, Object>> byKey = new LinkedHashMap<>();
        for (Map<String, Object> s : U.maps(blk.get("settings"))) byKey.put(U.str(s, "key"), s);
        for (Map.Entry<String, Object> e : values.entrySet()) {
            Map<String, Object> s = byKey.get(e.getKey());
            String name = U.str(blk, "name") + " → " + e.getKey();
            // (2026-12-01) a moving camera starts at a moment of the scene (when, like a sound's) plus offset seconds;
            // without when, at its seconds as before
            if (s == null && "camera".equals(U.str(blk, "kind")) && List.of("push", "pull", "pan", "face", "shake").contains(U.str(blk, "motion")) && List.of("when", "offset").contains(e.getKey())) {
                Object v = e.getValue();
                if (e.getKey().equals("when") && v != null && !"".equals(v) && !SFX_WHEN.matcher(String.valueOf(v)).matches())
                    return name + " is a moment like a sound's: start, end, text, word:first|last|<n>, enter|in|exit|path|pathend:characters.<n>|things.<n>, or action|actionend:characters.<n>.<k>|things.<n>.<k> (\"\" = at its seconds)";
                if (e.getKey().equals("offset") && (!(v instanceof Number n) || n.doubleValue() < -5 || n.doubleValue() > 30)) return name + " must be a number from -5 to 30 (seconds after the moment)";
                continue;
            }
            if (s == null) return name + ": no such setting";
            Object v = e.getValue();
            switch (U.str(s, "type")) {
                case "number" -> {
                    if (!(v instanceof Number n) || n.doubleValue() < U.num(s, "min") || n.doubleValue() > U.num(s, "max"))
                        return name + " must be a number from " + U.num(s, "min") + " to " + U.num(s, "max");
                }
                case "colour" -> { if (!(v instanceof String c) || !c.matches("#[0-9a-fA-F]{6}")) return name + " must be a colour like #ffcc00"; }
                case "select" -> { if (!U.list(s.get("options")).contains(v)) return name + " must be one of " + U.list(s.get("options")); }
                case "font" -> { if (Fonts.ALL.stream().noneMatch(f -> f[0].equals(String.valueOf(v)))) return name + ": unknown font"; }
                case "image" -> { if (!"".equals(v) && !Store.IMAGES.containsKey(String.valueOf(v))) return name + ": no such picture in Catalog → Images"; }
                case "audio" -> { if (!"".equals(v) && !Store.AUDIO.containsKey(String.valueOf(v))) return name + ": no such audio in Catalog → Audios"; }
                default -> { return name + ": can't be set"; }
            }
        }
        return null;
    }

    /** A template's slots and settings: every slot a block of its kind, settings only for keys those blocks have. */
    static String templateError(Map<String, Object> slots, Map<String, Object> settings) {
        for (String k : SLOTS) {
            Map<String, Object> b = block(U.str(slots, k));
            if (b == null || !U.str(b, "kind").equals(k)) return "slot " + k + " needs a " + k.replace('_', ' ') + " block";
        }
        for (String k : settings.keySet()) if (!SLOTS.contains(k)) return "settings: no slot " + k;
        for (String k : SLOTS) {
            String bad = valuesError(block(U.str(slots, k)), U.map(settings.get(k)));
            if (bad != null) return bad;
        }
        return null;
    }

    /** Where a template is used (projects, videos, scenes), for a refusal to delete it. */
    static List<String> usesOfTemplate(String id) {
        List<String> out = new ArrayList<>();
        for (Map<String, Object> p : Store.PROJECTS.values())
            if (U.str(p, "template").equals(id) || U.list(p.get("templates")).contains(id)) out.add("project “" + U.str(p, "name") + "”");
        for (Map<String, Object> r : Store.REELS.values()) {
            if (U.str(r, "template").equals(id) || U.list(r.get("templates")).contains(id)) out.add("video “" + U.str(r, "title") + "”");
            else for (Map<String, Object> c : U.maps(r.get("clips"))) if (U.str(c, "template").equals(id)) { out.add("a scene of “" + U.str(r, "title") + "”"); break; }
        }
        return out;
    }

    static List<String> usesOfBlock(String id) {
        List<String> out = new ArrayList<>();
        for (String tid : MY_TEMPLATES.keySet()) if (U.map(MY_TEMPLATES.get(tid).get("slots")).containsValue(id) || usesElement(MY_TEMPLATES.get(tid), id) || castBlock(MY_TEMPLATES.get(tid), id)) out.add("template “" + U.str(MY_TEMPLATES.get(tid), "name") + "”");
        for (Map<String, Object> p : Store.PROJECTS.values()) if (usesElement(p, id)) out.add("project “" + U.str(p, "name") + "” (Components → Elements)");
        for (Map<String, Object> r : Store.REELS.values()) {
            if (U.str(r, "sound").equals(id) || usesElement(r, id)) out.add("video “" + U.str(r, "title") + "”");
            else for (Map<String, Object> c : U.maps(r.get("clips"))) if (U.map(c.get("overrides")).containsValue(id) || usesElement(c, id) || castBlock(c, id)) { out.add("a scene of “" + U.str(r, "title") + "”"); break; }
        }
        return out;
    }
    /** (code review 2026-12-08 #10) a cast member (its template's or a scene's own cast) drawn by this Characters block. */
    private static boolean castBlock(Map<String, Object> x, String id) {
        Map<String, Object> cast = U.map(x.get("cast"));
        return U.maps(cast.get("characters")).stream().anyMatch(m -> U.str(m, "block").equals(id))
            || U.maps(U.map(cast.get("things")).get("items")).stream().anyMatch(m -> U.str(m, "block").equals(id));
    }
    private static boolean usesElement(Map<String, Object> x, String id) { return U.maps(x.get("elements")).stream().anyMatch(e -> U.str(e, "element").equals(id)); }

    // ------------------------------------------------------------ project, video and scene fields
    /** Checks a project's or video's template list (templates) and a video's sound block; the problem, or null. */
    static String listsError(Map<String, Object> body, boolean video) {
        String badVideos = Videos.listError(body.get("videos"));   // its Videos (Components → Videos; Defaults for every video → Videos)
        if (badVideos != null) return badVideos;
        String badVoices = Voice.voicesError(body.get("voices"));   // its named voices (Default settings → Voice)
        if (badVoices != null) return badVoices;
        if (!video) { String badStyles = Styles.picksError(body.get("styles")); if (badStyles != null) return badStyles; }   // its creation style (User instructions → Creation style)
        if (body.get("elements") != null) { String bad = elementsError(body.get("elements"), MAX_COMPONENT_ELEMENTS, true); if (bad != null) return "elements: " + bad; }   // Components → Elements
        if (body.get("audios") != null) {   // Components → Audio: sounds from Catalog → Audios it uses
            if (!(body.get("audios") instanceof List) || U.list(body.get("audios")).size() > 60) return "audios must be a list of at most 60 ids from Catalog → Audios";
            for (Object o : U.list(body.get("audios"))) if (!Store.AUDIO.containsKey(String.valueOf(o))) return "there's no audio '" + o + "' in Catalog → Audios";
        }
        if (body.containsKey("templates") && body.get("templates") != null) {
            if (!(body.get("templates") instanceof List)) return "templates must be a list of template ids or names";
            for (Object o : U.list(body.get("templates"))) if (resolve(o) == null) return "No template called “" + o + "”";
        }
        if (video && body.get("sound") != null && !"".equals(body.get("sound")) && resolveBlock("sound", body.get("sound")) == null) return "sound must be a Sound block";
        return null;
    }

    static void applyLists(Map<String, Object> target, Map<String, Object> body, boolean video) {
        Videos.applyList(target, body);
        if (body.containsKey("voices")) { List<Object> vs = Voice.cleanVoices(body.get("voices")); if (vs.isEmpty()) target.remove("voices"); else target.put("voices", vs); }
        if (!video && body.containsKey("styles")) { Map<String, Object> st = Styles.cleanPicks(body.get("styles")); if (st.isEmpty()) target.remove("styles"); else target.put("styles", st); Instructions.writeText(); }   // its instructions file (agents read its picks there)
        if (body.containsKey("elements")) { List<Object> els = body.get("elements") == null ? List.of() : elementsClean(body.get("elements")); if (els.isEmpty()) target.remove("elements"); else target.put("elements", els); }   // Components → Elements
        if (body.containsKey("audios")) {
            List<Object> ids = new ArrayList<>();
            for (Object o : U.list(body.get("audios"))) if (!ids.contains(String.valueOf(o))) ids.add(String.valueOf(o));
            if (ids.isEmpty()) target.remove("audios"); else target.put("audios", ids);
        }
        if (body.containsKey("templates")) {
            List<Object> ids = new ArrayList<>();
            for (Object o : U.list(body.get("templates"))) { String id = resolve(o); if (id != null && !ids.contains(id)) ids.add(id); }
            if (ids.isEmpty()) target.remove("templates"); else target.put("templates", ids);
        }
        if (video && body.containsKey("sound")) {
            String id = resolveBlock("sound", body.get("sound"));
            if (id == null) target.remove("sound"); else target.put("sound", id);
        }
    }

    /** SFX: sound effects pinned to moments of a scene, [{audio: a Catalog → Audios id, when, offset?: -5–30 s, volume?: 0–300 %}]
     *  (at most 12). when: start | end | text (the big text appears) | word:first | word:last | word:&lt;n&gt; (the n-th spoken word,
     *  from 0) | enter | in | exit | path | pathend : characters.&lt;n&gt; | things.&lt;n&gt; (it starts coming in, is in, starts going
     *  out, starts or ends its path). A template's are for every scene made with it; a scene's own replace them. */
    static final java.util.regex.Pattern SFX_WHEN = java.util.regex.Pattern.compile("start|end|text|word:(first|last|\\d{1,3})|(enter|in|exit|path|pathend):(characters|things)\\.\\d{1,2}|action(end)?:(characters|things)\\.\\d{1,2}\\.\\d|variant:(place|all|(characters|things)\\.\\d{1,2})\\.\\d");   // variant: a scene's variant change (2026-12-03)
    static String sfxError(Object v) {
        if (v == null) return null;
        if (!(v instanceof List) || U.list(v).size() > 12) return "sfx is a list of at most 12 sounds {audio, when, offset?, volume?}";
        for (Object o : U.list(v)) {
            if (!(o instanceof Map)) return "each sound is {audio, when, offset?, volume?}";
            Map<String, Object> x = U.map(o);
            for (String k : x.keySet()) if (!List.of("audio", "when", "offset", "volume").contains(k)) return "a sound has audio, when, offset and volume";
            if (!Store.AUDIO.containsKey(U.str(x, "audio"))) return "no sound '" + U.str(x, "audio") + "' in Catalog → Audios";
            if (!SFX_WHEN.matcher(U.str(x, "when")).matches()) return "a sound's when is start, end, text, word:first|last|<n>, enter|in|exit|path|pathend:characters.<n>|things.<n>, or action|actionend:characters.<n>.<k>|things.<n>.<k>";
            for (String k : List.of("offset", "volume")) if (x.get(k) != null && !(x.get(k) instanceof Number)) return k + " must be a number";
            if (!inRange(x.get("offset"), -5, 30) || !inRange(x.get("volume"), 0, 300)) return "a sound's offset is -5–30 s, its volume 0–300 %";
        }
        return null;
    }
    /** Background elements (2026-12-01): [{element: a BG elements block (id or name), image?: a Catalog → Images id,
     *  settings?: {that block's settings}, note?}], at most 8; problem, or null. */
    static final int MAX_ELEMENTS = 8;
    /** A project's or video's own elements (Components → Elements, 2026-12-01): ready ones its scenes pick from, each with a name. */
    static final int MAX_COMPONENT_ELEMENTS = 40;
    /** The movements a rigged element's parts do (2026-12-01): [{movement: a Catalog → Movements id, speed?, amount?}]. */
    static final int MAX_ELEMENT_MOVES = 4;
    static String elementsError(Object v) { return elementsError(v, MAX_ELEMENTS, false); }
    static String elementsError(Object v, int max, boolean named) {
        if (v == null) return null;
        if (!(v instanceof List) || U.list(v).size() > max) return "elements is a list of at most " + max + " background elements {" + (named ? "name, " : "") + "element, image, settings?, moves?}";
        int i = 0;
        List<String> keys = named ? List.of("name", "element", "image", "settings", "moves", "note") : List.of("element", "image", "settings", "moves", "note", "carry", "variant");   // carry: across cuts (2026-12-01); variant: only while the place shows it (2026-12-03)
        for (Object o : U.list(v)) {
            i++;
            if (!(o instanceof Map)) return "each element is {" + (named ? "name, " : "") + "element, image, settings?, moves?}";
            Map<String, Object> x = U.map(o);
            for (String k : x.keySet()) if (!keys.contains(k)) return "element " + i + ": it has " + String.join(", ", keys) + ", not " + k;
            if (named && (!(x.get("name") instanceof String) || U.str(x, "name").isBlank() || U.str(x, "name").length() > 80)) return "element " + i + ": give it a name (at most 80 characters)";
            if (x.get("carry") != null && !List.of("place", "any", "never").contains(String.valueOf(x.get("carry")))) return "element " + i + ": carry is place, any or never";
            if (x.get("moves") != null) {
                if (!(x.get("moves") instanceof List) || U.list(x.get("moves")).size() > MAX_ELEMENT_MOVES) return "element " + i + ": moves is a list of at most " + MAX_ELEMENT_MOVES + " movements {movement, speed?, amount?}";
                for (Object mo : U.list(x.get("moves"))) {
                    if (!(mo instanceof Map)) return "element " + i + ": each move is {movement, speed?, amount?}";
                    Map<String, Object> m = U.map(mo);
                    for (String k : m.keySet()) if (!List.of("movement", "speed", "amount").contains(k)) return "element " + i + ": a move has movement, speed and amount, not " + k;
                    if (Movements.get(U.str(m, "movement")) == null) return "element " + i + ": no movement '" + U.str(m, "movement") + "' in Catalog → Templates → Movements";
                    String badSA = Movements.speedAmountError(m, " (1 = as built)");
                    if (badSA != null) return "element " + i + ": " + badSA;
                }
            }
            String id = resolveBlock(ELEMENT, x.get("element"));
            if (id == null) return "element " + i + ": no BG elements block “" + x.get("element") + "” (Catalog → Template blocks → BG elements)";
            if (U.truthy(x, "image") && !Store.IMAGES.containsKey(U.str(x, "image"))) return "element " + i + ": no picture '" + U.str(x, "image") + "' in Catalog → Images";
            if (x.get("settings") != null && !(x.get("settings") instanceof Map)) return "element " + i + ": settings is {key: value}";
            String bad = valuesError(block(id), U.map(x.get("settings")));
            if (bad != null) return "element " + i + ": " + bad;
            if (U.str(x, "note").length() > 300) return "element " + i + ": a note is at most 300 characters";
        }
        return null;
    }
    /** The elements as saved: block names made ids, empty settings left out. */
    static List<Object> elementsClean(Object v) {
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> x : U.maps(v)) {
            Map<String, Object> e = U.obj("element", resolveBlock(ELEMENT, x.get("element")));
            if (U.truthy(x, "image")) e.put("image", U.str(x, "image"));
            if (!U.map(x.get("settings")).isEmpty()) e.put("settings", new LinkedHashMap<>(U.map(x.get("settings"))));
            if (U.truthy(x, "note")) e.put("note", U.str(x, "note").strip());
            if (List.of("any", "never").contains(U.str(x, "carry"))) e.put("carry", U.str(x, "carry"));   // across cuts ("place", the default, left out)
            if (U.truthy(x, "variant")) e.put("variant", U.str(x, "variant"));   // (2026-12-03) only while the scene's place shows that variant
            if (!U.list(x.get("moves")).isEmpty()) {
                List<Object> ms = new ArrayList<>();
                for (Map<String, Object> m : U.maps(x.get("moves"))) {
                    Map<String, Object> mm = U.obj("movement", U.str(m, "movement"));
                    for (String k : List.of("speed", "amount")) if (m.get(k) instanceof Number n && n.doubleValue() != 1) mm.put(k, n);
                    ms.add(mm);
                }
                e.put("moves", ms);
            }
            if (U.truthy(x, "name")) { Map<String, Object> named = U.obj("name", U.str(x, "name").strip()); named.putAll(e); e = named; }
            out.add(e);
        }
        return out;
    }
    /** Each element as a renderer needs it: its action (block), values, picture and filled instruction. */
    static List<Object> elementsSpec(Object v) {
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> x : U.maps(v)) {
            Map<String, Object> b = block(U.str(x, "element"));
            if (b == null) continue;
            Map<String, Object> values = new LinkedHashMap<>();
            for (Map<String, Object> s : U.maps(b.get("settings"))) values.put(U.str(s, "key"), s.get("default"));
            values.putAll(U.map(x.get("settings")));
            Map<String, Object> img = Store.IMAGES.get(U.str(x, "image"));
            List<Object> moves = new ArrayList<>();
            List<String> said = new ArrayList<>();
            for (Map<String, Object> m : U.maps(x.get("moves"))) {
                Map<String, Object> mv = Movements.get(U.str(m, "movement"));
                if (mv == null) continue;
                Map<String, Object> o = U.obj("movement", U.str(mv, "id"), "name", U.str(mv, "name"));
                for (String k : List.of("speed", "amount")) if (m.get(k) != null) o.put(k, m.get(k));
                moves.add(o);
                said.add("“" + U.str(mv, "name") + "”");
            }
            Map<String, Object> o = U.obj("element", U.str(b, "id"), "name", U.str(b, "name"), "motion", U.str(b, "motion"), "values", values,
                    "picture", img == null ? null : U.obj("id", U.str(img, "id"), "name", U.str(img, "name"), "file", "user-data/" + U.str(img, "file")),
                    "instruction", fill(b, values) + (img == null ? " (No picture is set yet, so it isn't drawn.)" : " Its picture: “" + U.str(img, "name") + "”.")
                            + (said.isEmpty() ? "" : " Its parts (a rigged picture) do " + String.join(", ", said) + " all the time, each copy a little out of step."));
            if (!moves.isEmpty()) o.put("moves", moves);
            out.add(o);
        }
        return out;
    }
    static String elementsText(List<Object> els) {
        StringBuilder sb = new StringBuilder();
        for (Object o : els) sb.append(U.str(U.map(o), "instruction")).append('\n');
        return sb.toString().strip();
    }

    // ---- (2026-12-08, Ayan: deleting a character or thing in Staging → Layers) nothing left pointing at one that's gone ----
    static final java.util.regex.Pattern MEMBER_REF = java.util.regex.Pattern.compile("(enter|in|exit|path|pathend|action|actionend|variant):(characters|things)\\.(\\d{1,2})(?:\\.(\\d{1,2}))?");

    /** How many characters a cast has (-1: as its layout says, not known here) and how many things (as the page counts them). */
    static int castCount(Map<String, Object> cast, String kind) {
        if (kind.equals("characters")) return cast != null && cast.get("characters") instanceof List<?> l ? l.size() : -1;
        Map<String, Object> th = cast == null ? Map.of() : U.map(cast.get("things"));
        return th.get("count") instanceof Number n ? n.intValue() : th.get("max") instanceof Number n ? n.intValue() : 3;
    }

    /** A moment naming a character or thing the cast doesn't have (or an action it doesn't have). */
    static boolean pointsPast(Map<String, Object> cast, Object when) {
        java.util.regex.Matcher m = MEMBER_REF.matcher(String.valueOf(when));
        if (when == null || !m.matches()) return false;
        int n = Integer.parseInt(m.group(3)), count = castCount(cast, m.group(2));
        if (count >= 0 && n >= count) return true;
        if (!m.group(1).startsWith("action") || m.group(4) == null) return false;
        List<Map<String, Object>> members = m.group(2).equals("characters") ? (cast != null && cast.get("characters") instanceof List ? U.maps(cast.get("characters")) : List.of()) : U.maps(U.map(cast == null ? null : cast.get("things")).get("items"));
        if (count < 0 && members.isEmpty()) return false;   // as its layout says, none set: nothing to check against
        List<Object> acts = n < members.size() ? U.list(members.get(n).get("actions")) : List.of();
        return Integer.parseInt(m.group(4)) >= acts.size();
    }

    /** Each map of a list whose field names one that's gone starts at the scene's start instead (its seconds kept). How many. */
    static int unpoint(Map<String, Object> cast, Object list, String field) {
        int n = 0;
        if (!(list instanceof List)) return 0;
        for (Object o : U.list(list)) if (o instanceof Map<?, ?> && pointsPast(cast, U.map(o).get(field))) { U.map(o).put(field, "start"); n++; }
        return n;
    }

    /** A template's or scene's own cast actions, sounds and camera: what names a missing one starts at the start. */
    static int unpointAll(Map<String, Object> cast, Map<String, Object> ownCast, Object sfx, Map<String, Object> camera) {
        int n = 0;
        if (ownCast != null) {
            if (ownCast.get("characters") instanceof List) for (Map<String, Object> c : U.maps(ownCast.get("characters"))) n += unpoint(cast, c.get("actions"), "when");
            for (Map<String, Object> t : U.maps(U.map(ownCast.get("things")).get("items"))) n += unpoint(cast, t.get("actions"), "when");
        }
        n += unpoint(cast, sfx, "when");
        if (camera != null && pointsPast(cast, camera.get("when"))) { camera.put("when", "start"); n++; }
        return n;
    }

    /** A scene after a save: its own actions, sounds, camera and voice pieces naming a character or thing its cast doesn't
     *  have start at the scene's start; its own pictures' layers, looks and variants of one that's gone are dropped. */
    static void unpointScene(Map<String, Object> reel, Map<String, Object> clip) {
        Map<String, Object> video = Scenes.effective(Model.project(reel), reel);
        String tid = U.truthy(clip, "template") ? U.str(clip, "template") : U.str(video, "template");
        Map<String, Object> t = rawTemplate(tid);
        if (t == null) return;
        Map<String, Object> cast = clip.get("cast") instanceof Map ? U.map(clip.get("cast")) : t.get("cast") instanceof Map ? U.map(t.get("cast")) : null;
        Map<String, Object> ts = U.map(clip.get("template_settings"));
        unpointAll(cast, clip.get("cast") instanceof Map ? U.map(clip.get("cast")) : null, clip.get("sfx"), ts.get("camera") instanceof Map ? U.map(ts.get("camera")) : null);
        unpoint(cast, clip.get("voice_more"), "start");
        if (clip.get("images") instanceof Map) {
            Map<String, Object> im = U.map(clip.get("images"));
            for (String part : List.of("layers", "morphs", "variants")) if (im.get(part) instanceof Map) {
                U.map(im.get(part)).keySet().removeIf((k) -> { String[] kk = k.split("\\."); if (kk.length != 2 || !kk[1].matches("\\d+")) return false; int c = castCount(cast, kk[0]); return c >= 0 && Integer.parseInt(kk[1]) >= c; });
                if (U.map(im.get(part)).isEmpty()) im.remove(part);
            }
        }
    }

    /** A template as a scene uses it: its blocks with the scene's own, and the scene's own cast and SFX when it has them. */
    static Map<String, Object> forScene(Map<String, Object> t, Map<String, Object> clip) {
        Map<String, Object> o = new LinkedHashMap<>(withOverrides(t, U.map(clip.get("overrides"))));
        if (clip.get("cast") instanceof Map) o.put("cast", clip.get("cast"));
        if (clip.get("sfx") instanceof List) o.put("sfx", clip.get("sfx"));
        if (clip.get("elements") instanceof List) o.put("elements", clip.get("elements"));
        return o;
    }

    /** A scene's template and overrides: problem, or null. */
    static String sceneError(Map<String, Object> body) {
        if (body.get("cast") != null) { String bad = castError(body.get("cast")); if (bad != null) return "cast: " + bad; }   // its own cast (its template pop-up → Cast)
        if (body.get("sfx") != null) { String bad = sfxError(body.get("sfx")); if (bad != null) return "sfx: " + bad; }
        if (body.get("elements") != null) { String bad = elementsError(body.get("elements")); if (bad != null) return "elements: " + bad; }   // its own background elements
        if (body.get("template") != null && !"".equals(body.get("template")) && resolve(body.get("template")) == null) return "No template called “" + body.get("template") + "”";
        if (body.get("overrides") != null) {
            if (!(body.get("overrides") instanceof Map)) return "overrides must be {slot: block}";
            for (Map.Entry<String, Object> e : U.map(body.get("overrides")).entrySet()) {
                if (!SLOTS.contains(e.getKey())) return "overrides: no slot " + e.getKey() + " (slots: " + SLOTS + ")";
                if (e.getValue() != null && !"".equals(e.getValue()) && resolveBlock(e.getKey(), e.getValue()) == null) return "overrides: no " + e.getKey().replace('_', ' ') + " block “" + e.getValue() + "”";
            }
        }
        return null;
    }

    static void applyScene(Map<String, Object> clip, Map<String, Object> body) {
        if (body.containsKey("cast")) { Map<String, Object> c = U.clean(U.map(body.get("cast"))); if (body.get("cast") == null || c.isEmpty()) clip.remove("cast"); else clip.put("cast", c); }   // null: the template's
        if (body.containsKey("sfx")) { if (body.get("sfx") == null) clip.remove("sfx"); else clip.put("sfx", new ArrayList<>(U.list(body.get("sfx")))); }   // null: the template's; [] = none
        if (body.containsKey("elements")) { if (body.get("elements") == null) clip.remove("elements"); else clip.put("elements", elementsClean(body.get("elements"))); }   // null: the template's; [] = none
        if (body.containsKey("template")) { String id = resolve(body.get("template")); if (id == null) clip.remove("template"); else clip.put("template", id); }
        if (body.containsKey("overrides")) {
            Map<String, Object> o = new LinkedHashMap<>();
            for (Map.Entry<String, Object> e : U.map(body.get("overrides")).entrySet()) {
                String id = resolveBlock(e.getKey(), e.getValue());
                if (id != null) o.put(e.getKey(), id);
            }
            if (o.isEmpty()) clip.remove("overrides"); else clip.put("overrides", o);
        }
        if (body.containsKey("template_settings")) {
            Map<String, Object> ts = new LinkedHashMap<>();
            for (Map.Entry<String, Object> e : U.map(body.get("template_settings")).entrySet()) if (!U.map(e.getValue()).isEmpty()) ts.put(e.getKey(), U.map(e.getValue()));
            if (ts.isEmpty()) clip.remove("template_settings"); else clip.put("template_settings", ts);
        }
    }

    /** What a clip shows about its template: which applies, its sound, and what's missing. */
    static void addEffective(Map<String, Object> out, Map<String, Object> reel, Map<String, Object> clip, Map<String, Object> video) {
        String t = U.truthy(clip, "template") ? U.str(clip, "template") : U.str(video, "template");
        out.put("template_effective", t);
        Map<String, Object> raw = t.isEmpty() ? null : rawTemplate(t);
        out.put("sound_effective", U.truthy(reel, "sound") ? U.str(reel, "sound") : raw == null ? "" : U.str(U.map(raw.get("slots")), "sound"));
        out.put("template_check", check(reel, clip, t));
    }

    // ------------------------------------------------------------ routes
    /** POST /templates/blocks {id?, from, name, note?, values?}; DELETE /templates/blocks/&lt;id&gt;;
     *  POST /templates {id?, from?, name, note?, slots, settings?}; DELETE /templates/&lt;id&gt;. */
    static Api.Resp route(Api.Req q) throws IOException {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("templates")) return null;
        load();
        Map<String, Object> body = q.body();
        if (p.size() == 2 && p.get(1).equals("tags") && q.method().equals("POST")) {   // {id: a template or block, tags: [..]}
            String id = U.str(body, "id");
            if (rawTemplate(id) == null && block(id) == null) return Api.Resp.err(404, "No template or block '" + id + "'.");
            List<Object> tags = Library.tags(body.get("tags"));
            if (tags == null) return Api.Resp.err(400, Library.TAGS_ERROR);
            synchronized (Templates.class) {
                if (tags.isEmpty()) tagsMap().remove(id); else tagsMap().put(id, tags);
                Store.writeJson(tagsPath(), tagsMap());
            }
            return Api.Resp.ok(U.obj("id", id, "tags", tags));
        }
        boolean blocks = p.size() >= 2 && p.get(1).equals("blocks");
        if (blocks && p.size() == 2 && q.method().equals("POST")) {
            String id = U.str(body, "id");
            Map<String, Object> mine = id.isEmpty() ? null : MY_BLOCKS.get(id);
            if (!id.isEmpty() && mine == null) return Api.Resp.err(400, builtinBlock(id) != null ? "Built-in blocks can't be changed: duplicate it (send from) and change the copy." : "No such block.");
            Map<String, Object> from = mine == null ? block(U.str(body, "from")) : null;
            if (mine == null && from == null) return Api.Resp.err(400, "Say which block to start from (from: a block id).");
            String kind = mine != null ? U.str(mine, "kind") : U.str(from, "kind");
            Map<String, Object> base = builtinBlock(mine != null ? U.str(mine, "base") : from.containsKey("base") ? U.str(from, "base") : U.str(from, "id"));
            String name = body.containsKey("name") ? U.str(body, "name").strip() : mine != null ? U.str(mine, "name") : U.str(from, "name") + " (copy)";
            if (name.isEmpty() || name.length() > 60) return Api.Resp.err(400, "Give the block a name of at most 60 characters.");
            Map<String, Object> values = new LinkedHashMap<>(mine != null ? U.map(mine.get("values")) : U.obj());
            if (mine == null) for (Map<String, Object> s : U.maps(from.get("settings"))) values.put(U.str(s, "key"), s.get("default"));   // the copy starts as its source
            if (body.get("values") != null) values.putAll(U.map(body.get("values")));
            String bad = valuesError(base, values);
            if (bad != null) return Api.Resp.err(400, bad);
            if (body.containsKey("custom")) {   // its own movement, on top of what its base block does
                String badC = customError(kind, body.get("custom"));
                if (badC != null) return Api.Resp.err(400, badC);
            }
            Map<String, Object> b = mine != null ? mine : U.obj("id", U.newId("b"), "kind", kind, "base", U.str(base, "id"), "created", U.stamp());
            if (body.containsKey("custom")) { if (body.get("custom") == null) b.remove("custom"); else b.put("custom", U.clean(U.map(body.get("custom")))); }
            else if (mine == null && from.get("custom") != null) b.put("custom", from.get("custom"));
            b.put("name", name);
            b.put("note", body.containsKey("note") ? U.str(body, "note").strip() : mine != null ? U.str(mine, "note") : U.str(from, "note"));
            b.put("values", values);
            MY_BLOCKS.put(U.str(b, "id"), b);
            Store.writeJson(blockPath(kind, U.str(b, "id")), b);
            return Api.Resp.ok(block(U.str(b, "id")));
        }
        if (blocks && p.size() == 3 && q.method().equals("DELETE")) {
            Map<String, Object> mine = MY_BLOCKS.get(p.get(2));
            if (mine == null) return Api.Resp.err(400, builtinBlock(p.get(2)) != null ? "Built-in blocks can't be removed." : "No such block.");
            List<String> uses = usesOfBlock(p.get(2));
            if (!uses.isEmpty()) return Api.Resp.err(400, "It's used by " + String.join(", ", uses) + ". Change those first.");
            MY_BLOCKS.remove(p.get(2));
            Path f = blockPath(U.str(mine, "kind"), p.get(2));
            Bin.put("block", U.str(mine, "name"), List.of(f), U.obj("id", p.get(2)));   // into Recently deleted
            Store.touch(f);
            return Api.Resp.ok(U.obj("ok", true));
        }
        if (!blocks && p.size() == 1 && q.method().equals("POST")) {
            String id = U.str(body, "id");
            if (!id.isEmpty() && isBuiltinTemplate(id)) return Api.Resp.err(400, "Built-in templates can't be changed: duplicate it (send from) and change the copy.");
            Map<String, Object> mine = id.isEmpty() ? null : MY_TEMPLATES.get(id);
            if (!id.isEmpty() && mine == null) return Api.Resp.err(404, "No such template.");
            Map<String, Object> from = mine == null && U.truthy(body, "from") ? rawTemplate(U.str(body, "from")) : null;
            if (mine == null && U.truthy(body, "from") && from == null) return Api.Resp.err(400, "No template to start from: " + U.str(body, "from"));
            Map<String, Object> start = mine != null ? mine : from != null ? from : U.obj();
            String name = body.containsKey("name") ? U.str(body, "name").strip() : mine != null ? U.str(mine, "name") : from != null ? U.str(from, "name") + " (copy)" : "";
            if (name.isEmpty() || name.length() > 60) return Api.Resp.err(400, "Give the template a name of at most 60 characters.");
            for (Object o : allTemplates()) {
                Map<String, Object> other = U.map(o);
                if (U.str(other, "name").equalsIgnoreCase(name) && !U.str(other, "id").equals(id)) return Api.Resp.err(400, "There's already a template called “" + name + "”.");
            }
            Map<String, Object> slots = new LinkedHashMap<>(U.map(start.get("slots")));
            if (body.get("slots") != null) for (Map.Entry<String, Object> e : U.map(body.get("slots")).entrySet()) {
                String bid = SLOTS.contains(e.getKey()) ? resolveBlock(e.getKey(), e.getValue()) : null;
                if (bid == null) return Api.Resp.err(400, "slot " + e.getKey() + ": no such " + e.getKey().replace('_', ' ') + " block “" + e.getValue() + "”");
                slots.put(e.getKey(), bid);
            }
            Map<String, Object> settings = new LinkedHashMap<>();
            for (Map.Entry<String, Object> e : U.map(start.get("settings")).entrySet()) settings.put(e.getKey(), new LinkedHashMap<>(U.map(e.getValue())));
            if (body.get("settings") != null) {
                settings.clear();
                for (Map.Entry<String, Object> e : U.map(body.get("settings")).entrySet()) if (!U.map(e.getValue()).isEmpty()) settings.put(e.getKey(), U.map(e.getValue()));
            }
            if (body.get("settings") == null)   // settings of a block no longer in its slot go with it
                for (String k : new ArrayList<>(settings.keySet())) if (!U.str(slots, k).equals(U.str(U.map(start.get("slots")), k))) settings.remove(k);
            String bad = templateError(slots, settings);
            if (bad != null) return Api.Resp.err(400, bad);
            // (code review 2026-12-02 #4) built on a copy: a check below that fails leaves the live template as it was
            Map<String, Object> t = mine != null ? new LinkedHashMap<>(mine) : U.obj("id", U.newId("t"), "created", U.stamp());
            t.put("name", name);
            t.put("note", body.containsKey("note") ? U.str(body, "note").strip() : U.str(start, "note"));
            if (U.str(t, "note").length() > 300) return Api.Resp.err(400, "The note is at most 300 characters.");
            t.put("slots", slots);
            t.put("settings", settings);
            // (code review 2026-12-08 #27) a copy (from) keeps every part of its template the body leaves out, as ⧉ Duplicate does
            if (from != null) for (String k : List.of("instructions_own", "cast", "sfx", "elements", "bg_motion", "needs_own"))
                if (!body.containsKey(k) && from.get(k) != null) t.put(k, Json.parse(Json.write(from.get(k))));
            if (body.containsKey("instructions_own")) {   // the owner's own words for renderers and agents (✨ writes them from the template)
                String io = body.get("instructions_own") == null ? "" : U.str(body, "instructions_own").strip();
                if (io.length() > 6000) return Api.Resp.err(400, "Its instructions are at most 6,000 characters.");
                if (io.isEmpty()) t.remove("instructions_own"); else t.put("instructions_own", io);
            }
            if (body.containsKey("cast")) {   // its characters and things, each with its own place, size, look and move
                String badCast = castError(body.get("cast"));
                if (badCast != null) return Api.Resp.err(400, badCast);
                Map<String, Object> cast = U.clean(U.map(body.get("cast")));
                if (body.get("cast") == null || cast.isEmpty()) t.remove("cast"); else t.put("cast", cast);
            }
            if (body.containsKey("sfx")) {   // its sound effects, pinned to moments (the template editor's 🔊 SFX)
                String badSfx = sfxError(body.get("sfx"));
                if (badSfx != null) return Api.Resp.err(400, badSfx);
                if (body.get("sfx") == null || U.list(body.get("sfx")).isEmpty()) t.remove("sfx"); else t.put("sfx", new ArrayList<>(U.list(body.get("sfx"))));
            }
            if (body.containsKey("elements")) {   // things moving in its background (Background → Elements)
                String badEl = elementsError(body.get("elements"));
                if (badEl != null) return Api.Resp.err(400, badEl);
                if (body.get("elements") == null || U.list(body.get("elements")).isEmpty()) t.remove("elements"); else t.put("elements", elementsClean(body.get("elements")));
            }
            if (body.containsKey("bg_motion")) {   // (2026-12-02) motion drawn over its background picture (Backgrounds → Motion on top)
                List<String> mo = Videos.motions(body.get("bg_motion"));
                if (mo == null) return Api.Resp.err(400, "bg_motion is a list of at most 6 of " + String.join(", ", Videos.MOTIONS));
                if (mo.isEmpty()) t.remove("bg_motion"); else t.put("bg_motion", new ArrayList<Object>(mo));
            }
            if (body.containsKey("needs_own")) {   // What it needs, as the owner set it (else worked out from its blocks)
                String badNeeds = needsOwnError(body.get("needs_own"));
                if (badNeeds != null) return Api.Resp.err(400, badNeeds);
                Map<String, Object> no = new LinkedHashMap<>();
                for (var e : U.map(body.get("needs_own")).entrySet()) if (e.getValue() != null) no.put(e.getKey(), e.getValue() instanceof Number n ? (Object) n.longValue() : e.getValue());
                if (no.isEmpty()) t.remove("needs_own"); else t.put("needs_own", no);
            }
            if (t.get("cast") instanceof Map || t.get("sfx") instanceof List || U.map(t.get("settings")).get("camera") instanceof Map)   // (2026-12-08) nothing pointing at a character or thing it doesn't have
                unpointAll(t.get("cast") instanceof Map ? U.map(t.get("cast")) : null, t.get("cast") instanceof Map ? U.map(t.get("cast")) : null, t.get("sfx"), U.map(t.get("settings")).get("camera") instanceof Map ? U.map(U.map(t.get("settings")).get("camera")) : null);
            MY_TEMPLATES.put(U.str(t, "id"), t);
            Store.writeJson(templatePath(U.str(t, "id")), t);
            return Api.Resp.ok(template(U.str(t, "id")));
        }
        if (!blocks && p.size() == 2 && q.method().equals("DELETE")) {
            if (isBuiltinTemplate(p.get(1))) return Api.Resp.err(400, "Built-in templates can't be removed.");
            if (!MY_TEMPLATES.containsKey(p.get(1))) return Api.Resp.err(404, "No such template.");
            List<String> uses = usesOfTemplate(p.get(1));
            if (!uses.isEmpty()) return Api.Resp.err(400, "It's used by " + String.join(", ", uses) + ". Change those first.");
            Bin.put("template", U.str(MY_TEMPLATES.remove(p.get(1)), "name"), List.of(templatePath(p.get(1))), U.obj("id", p.get(1)));   // into Recently deleted
            Store.touch(templatePath(p.get(1)));
            return Api.Resp.ok(U.obj("ok", true));
        }
        return null;
    }

}
