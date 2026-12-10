package pixelstudios.templates;

import pixelstudios.store.TemplateData;
import pixelstudios.store.Layout;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.StoreLoader;
import pixelstudios.config.Config;
import pixelstudios.util.U;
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
public final class Templates {
    private Templates() {}

    public static final List<String> SLOTS = List.of("layout", "background", "character", "things", "big_text", "captions", "camera", "transition", "sound");
    /** Every kind of block: the slots, and background elements (2026-12-01: actions a template's Background → Elements
     *  gives pictures to; not a slot: a template has a list of them, {@link #elementsError}). */
    public static final String ELEMENT = "bg_element";
    static final List<String> BLOCK_KINDS = java.util.stream.Stream.concat(SLOTS.stream(), java.util.stream.Stream.of(ELEMENT)).toList();
    private static Map<String, Object> builtinFile, builtinTemplatesFile;
    private static boolean loaded;
    /** The block a slot gets in a template made before that slot existed (things: small in the corners, as they were). */
    static final Map<String, String> SLOT_DEFAULTS = Map.of("things", "things-corners");

    static Path dir() { return Layout.dir("templates"); }   // user-data/catalog/ (Catalog)
    public static Path blockPath(String kind, String id) { return dir().resolve("blocks").resolve(kind).resolve(id + ".json"); }
    public static Path templatePath(String id) { return dir().resolve("templates").resolve(id + ".json"); }

    private static Map<String, Object> readApp(String name) {
        return StoreFiles.readJson(Config.APP.resolve("templates").resolve(name), U.obj());
    }

    /** The owner's blocks and templates, read once (then kept in step with every change). */
    public static synchronized void load() {
        if (loaded) return;
        loaded = true;
        builtinFile = readApp("blocks.json");
        builtinTemplatesFile = readApp("templates.json");
        for (String kind : BLOCK_KINDS) StoreLoader.loadDir(dir().resolve("blocks").resolve(kind), TemplateData.MY_BLOCKS);
        StoreLoader.loadDir(dir().resolve("templates"), TemplateData.MY_TEMPLATES);
        for (Map<String, Object> t : U.maps(builtinTemplatesFile.get("templates"))) fillSlots(t);
        for (Map<String, Object> t : TemplateData.MY_TEMPLATES.values()) fillSlots(t);
    }

    /** A slot added since the template was made gets its default block (in memory; the file is rewritten when it's saved). */
    static void fillSlots(Map<String, Object> t) {
        Map<String, Object> slots = new LinkedHashMap<>(U.map(t.get("slots")));
        boolean added = false;
        for (Map.Entry<String, String> e : SLOT_DEFAULTS.entrySet()) if (!slots.containsKey(e.getKey())) { slots.put(e.getKey(), e.getValue()); added = true; }
        if (added) t.put("slots", slots);
    }

    public static synchronized void reload() { loaded = false; TemplateData.MY_BLOCKS.clear(); TemplateData.MY_TEMPLATES.clear(); TAGS = null; load(); }

    // ------------------------------------------------------------ the owner's tags on templates and blocks (built-in ones too)
    // user-data/templates/tags.json = {template or block id: [tag, ...]}, filtered by in Catalog → Templates / Motion Instructions.
    private static Map<String, Object> TAGS = null;
    public static Path tagsPath() { return dir().resolve("tags.json"); }
    public static synchronized Map<String, Object> tagsMap() {
        if (TAGS == null) TAGS = new LinkedHashMap<>(StoreFiles.readJson(tagsPath(), U.obj()));
        return TAGS;
    }
    static List<Object> tagsOf(String id) { return U.list(tagsMap().get(id)); }
    private static Map<String, Object> withTags(Map<String, Object> x) { if (x != null) x.put("tags", tagsOf(U.str(x, "id"))); return x; }

    static List<Map<String, Object>> builtinBlocks() { load(); return U.maps(builtinFile.get("blocks")); }
    static List<Map<String, Object>> builtinTemplates() { load(); return U.maps(builtinTemplatesFile.get("templates")); }

    public static Map<String, Object> builtinBlock(String id) {
        for (Map<String, Object> b : builtinBlocks()) if (U.str(b, "id").equals(id)) return b;
        return null;
    }

    /** A block as the page sees it: its settings (with the owner's values as their defaults), what it needs, whose it is. */
    public static Map<String, Object> block(String id) {
        load();
        Map<String, Object> b = builtinBlock(id);
        if (b != null) { Map<String, Object> o = new LinkedHashMap<>(b); o.put("builtin", true); return o; }
        Map<String, Object> mine = TemplateData.MY_BLOCKS.get(id);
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
    public static String customError(String kind, Object v) {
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
        for (String id : TemplateData.MY_BLOCKS.keySet()) { Map<String, Object> b = block(id); if (b != null) out.add(withTags(b)); }
        return out;
    }

    public static Map<String, Object> rawTemplate(String id) {
        load();
        for (Map<String, Object> t : builtinTemplates()) if (U.str(t, "id").equals(id)) return t;
        return TemplateData.MY_TEMPLATES.get(id);
    }

    public static boolean isBuiltinTemplate(String id) { return builtinTemplates().stream().anyMatch(t -> U.str(t, "id").equals(id)); }

    /** A template as the page sees it, with what it needs and whose it is. */
    public static Map<String, Object> template(String id) {
        Map<String, Object> t = rawTemplate(id);
        if (t == null) return null;
        Map<String, Object> o = new LinkedHashMap<>(t);
        o.remove("_v"); o.remove("_at");
        if (!o.containsKey("settings")) o.put("settings", U.obj());
        o.put("builtin", isBuiltinTemplate(id));
        o.put("needs", TemplateNeeds.needs(t));
        o.put("instructions", (TemplateSpec.specText(TemplateSpec.slotsSpec(t, U.obj(), U.obj())) + "\n" + TemplateElements.elementsText(TemplateElements.elementsSpec(t.get("elements")))).strip());   // what a renderer or a model follows
        if (U.truthy(t, "instructions_own")) o.put("instructions", U.str(t, "instructions_own") + "\n\n" + U.str(o, "instructions"));   // the owner's words first
        return o;
    }

    public static List<Object> allTemplates() {
        load();
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> t : builtinTemplates()) out.add(withTags(template(U.str(t, "id"))));
        for (String id : TemplateData.MY_TEMPLATES.keySet()) out.add(withTags(template(id)));
        return out;
    }

    /** For /state: the kinds of block, every block and every template. */
    public static Map<String, Object> out() {
        load();
        return U.obj("kinds", builtinFile.get("kinds"), "blocks", allBlocks(), "templates", allTemplates());
    }
}
