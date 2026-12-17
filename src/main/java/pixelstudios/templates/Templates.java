package pixelstudios.templates;

import pixelstudios.addons.AddOnData;
import java.util.function.BiConsumer;
import pixelstudios.templates.api.TemplateKeys;
import pixelstudios.util.Keys;
import pixelstudios.store.dao.TemplateDao;
import pixelstudios.store.TemplateData;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.StoreLoader;
import pixelstudios.config.Config;
import pixelstudios.util.Util;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Templates for scenes the studio makes itself (Resources → Templates, shared by every project).
 *
 * <p>A <b>block</b> is a style and motion preset of one kind (a layout, background, character move, big text, captions,
 * camera move, transition or sound), never a picture: pictures come from the scene's story items. Built-in blocks are
 * part of the app (src/main/resources/templates/blocks/&lt;kind&gt;/&lt;id&gt;.json); the owner's own are copies with their own values, one file each in
 * user-data/templates/blocks/&lt;kind&gt;/&lt;id&gt;.json: {id, kind, base (the built-in block it moves like), name, note, values}.
 *
 * <p>A <b>template</b> picks one block per slot and may set their settings for itself: {id, name, note, slots: {kind:
 * block id}, settings: {kind: {key: value}}}. Built-in ones are in src/main/resources/templates/templates/&lt;id&gt;.json; the owner's in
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
    private static Map<String, Object> kindsFile;
    private static List<Map<String, Object>> builtinBlockList, builtinTemplateList;
    private static boolean loaded;
    /** The block a slot gets in a template made before that slot existed (things: small in the corners, as they were). */
    static final Map<String, String> SLOT_DEFAULTS = Map.of("things", "things-corners");

    static Path dir() { return TemplateDao.dir(); }   // user-data/catalog/ (Catalog)
    public static Path blockPath(String kind, String id) { return TemplateDao.blockFile(kind, id); }
    public static Path templatePath(String id) { return TemplateDao.templateFile(id); }

    /** One set of blocks and templates, the app's or the owner's: blocks/&lt;kind&gt;/&lt;id&gt;.json and templates/&lt;id&gt;.json. */
    private static void readSet(Path root, BiConsumer<String, Map<String, Object>> blocks, BiConsumer<String, Map<String, Object>> templates) {
        for (String kind : BLOCK_KINDS) StoreLoader.loadDir(root.resolve("blocks").resolve(kind), blocks);
        StoreLoader.loadDir(root.resolve("templates"), templates);
    }

    /** Built-in ones as their files' "order" puts them (it only sorts: it is not part of the block or template). */
    private static List<Map<String, Object>> inOrder(Map<String, Map<String, Object>> read) {
        List<Map<String, Object>> out = new ArrayList<>(read.values());
        out.sort(Comparator.comparingDouble(x -> Util.num(x, "order")));
        out.forEach(x -> x.remove("order"));
        return out;
    }

    /** The owner's blocks and templates, read once (then kept in step with every change). */
    public static synchronized void load() {
        if (loaded) return;
        loaded = true;
        Path app = Config.app().resolve("src/main/resources/templates");
        kindsFile = StoreFiles.readJson(app.resolve("kinds.json"), Util.obj());
        Map<String, Map<String, Object>> blocks = new LinkedHashMap<>(), templates = new LinkedHashMap<>();
        readSet(app, blocks::put, templates::put);
        builtinBlockList = inOrder(blocks);
        builtinTemplateList = inOrder(templates);
        readSet(dir(), TemplateData::putBlock, TemplateData::putTemplate);
        for (Map<String, Object> t : builtinTemplateList) fillSlots(t);
        for (Map<String, Object> t : TemplateData.MY_TEMPLATES.values()) fillSlots(t);
    }

    /** A slot added since the template was made gets its default block (in memory; the file is rewritten when it's saved). */
    static void fillSlots(Map<String, Object> t) {
        Map<String, Object> slots = new LinkedHashMap<>(Util.map(t.get(Keys.SLOTS)));
        boolean added = false;
        for (Map.Entry<String, String> e : SLOT_DEFAULTS.entrySet()) if (!slots.containsKey(e.getKey())) { slots.put(e.getKey(), e.getValue()); added = true; }
        if (added) t.put(Keys.SLOTS, slots);
    }

    public static synchronized void reload() { loaded = false; TemplateData.clear(); TAGS = null; load(); }

    // ------------------------------------------------------------ the owner's tags on templates and blocks (built-in ones too)
    // user-data/templates/tags.json = {template or block id: [tag, ...]}, filtered by in Catalog → Templates / Motion Instructions.
    private static Map<String, Object> TAGS = null;
    public static Path tagsPath() { return TemplateDao.tagsFile(); }
    public static synchronized Map<String, Object> tagsMap() {
        if (TAGS == null) TAGS = new LinkedHashMap<>(StoreFiles.readJson(tagsPath(), Util.obj()));
        return TAGS;
    }
    static List<Object> tagsOf(String id) { return Util.list(tagsMap().get(id)); }
    private static Map<String, Object> withTags(Map<String, Object> x) { if (x != null) x.put(Keys.TAGS, tagsOf(Util.str(x, Keys.ID))); return x; }

    static List<Map<String, Object>> builtinBlocks() { load(); return builtinBlockList; }
    static List<Map<String, Object>> builtinTemplates() { load(); return builtinTemplateList; }

    public static Map<String, Object> builtinBlock(String id) {
        for (Map<String, Object> b : builtinBlocks()) if (Util.str(b, Keys.ID).equals(id)) return b;
        return null;
    }

    /** A block as the page sees it: its settings (with the owner's values as their defaults), what it needs, whose it is. */
    public static Map<String, Object> block(String id) {
        load();
        Map<String, Object> b = builtinBlock(id);
        if (b != null) { Map<String, Object> o = new LinkedHashMap<>(b); o.put(Keys.BUILTIN, true); o.put(Keys.SETTINGS, AddOnData.withBlockSettings(Util.str(b, Keys.KIND), Util.str(b, Keys.MOTION), Util.maps(b.get(Keys.SETTINGS)))); return o; }   // (with what installed add-ons add to its kind, 2026-12-12)
        Map<String, Object> mine = TemplateData.MY_BLOCKS.get(id);
        if (mine == null) return null;
        Map<String, Object> base = builtinBlock(Util.str(mine, TemplateKeys.BASE));
        if (base == null) return null;
        Map<String, Object> o = new LinkedHashMap<>(base);
        o.put(Keys.ID, id); o.put(Keys.NAME, Util.str(mine, Keys.NAME)); o.put(Keys.NOTE, Util.str(mine, Keys.NOTE)); o.put(TemplateKeys.BASE, Util.str(mine, TemplateKeys.BASE));
        o.put(Keys.BUILTIN, false); o.put(Keys.CREATED, Util.str(mine, Keys.CREATED));
        Map<String, Object> vals = Util.map(mine.get(Keys.VALUES));
        List<Object> settings = new ArrayList<>();
        for (Object so : AddOnData.withBlockSettings(Util.str(base, Keys.KIND), Util.str(base, Keys.MOTION), Util.maps(base.get(Keys.SETTINGS)))) {
            Map<String, Object> s = Util.map(so), c = new LinkedHashMap<>(s);
            if (vals.containsKey(Util.str(s, Keys.KEY))) c.put(Keys.DEFAULT, vals.get(Util.str(s, Keys.KEY)));
            settings.add(c);
        }
        o.put(Keys.SETTINGS, settings);
        if (mine.get(Keys.CUSTOM) instanceof Map<?, ?> c) {   // its own movement: what the page draws, and words for a renderer or a model
            o.put(Keys.CUSTOM, c);
            Map<String, Object> cm = Util.map(c);
            o.put(TemplateKeys.INSTRUCTION, Util.str(o, TemplateKeys.INSTRUCTION) + " Also, its own movement on the " + Util.str(o, Keys.KIND).replace('_', ' ') + ": CSS keyframes {" + Util.str(cm, TemplateKeys.KEYFRAMES)
                    + "} over " + Util.num(cm, Keys.DURATION) + " s" + (Util.num(cm, Keys.DELAY) > 0 ? ", starting at " + Util.num(cm, Keys.DELAY) + " s" : "")
                    + ("end".equals(Util.str(cm, Keys.AT)) ? ", timed to end with the scene" : "") + (Util.truthy(cm, Keys.LOOP) ? ", repeating" : "") + ".");
        }
        return o;
    }

    /** Kinds of block that can have a movement of their own, and what it may animate. */
    static final List<String> CUSTOM_KINDS = List.of("background", "character", "things", "big_text", "camera", "transition");
    public static String customError(String kind, Object v) {
        if (v == null) return null;
        if (!CUSTOM_KINDS.contains(kind)) return "A " + kind.replace('_', ' ') + " block can't have a movement of its own.";
        if (!(v instanceof Map)) return "custom must be {keyframes, duration, delay?, easing?, loop?, at?}";
        Map<String, Object> c = Util.map(v);
        for (String k : c.keySet()) if (!List.of("keyframes", "duration", "delay", "easing", "loop", "at").contains(k)) return "custom: unknown part '" + k + "'";
        String kf = Util.str(c, TemplateKeys.KEYFRAMES).strip();
        if (kf.isEmpty() || kf.length() > 3000) return "Write its keyframes (at most 3,000 characters), e.g. from{opacity:0}to{opacity:1}";
        if (!kf.matches("[\\sa-z0-9%,.(){}:;#+\\-]*")) return "Keyframes may use only letters, numbers, % , . ( ) { } : ; # + and -";
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("([a-z-]+)\\s*:").matcher(kf);
        while (m.find()) if (!List.of("transform", "translate", "rotate", "scale", "opacity", "filter").contains(m.group(1))) return "Keyframes may change only transform, translate, rotate, scale, opacity and filter (not " + m.group(1) + ")";
        int open = 0;
        for (char ch : kf.toCharArray()) { if (ch == '{') open++; if (ch == '}') open--; if (open < 0) return "Keyframes: a } without its {"; }
        if (open != 0) return "Keyframes: every { needs its }";
        if (!(c.get(Keys.DURATION) instanceof Number d) || d.doubleValue() < 0.1 || d.doubleValue() > 60) return "duration is 0.1 to 60 s";
        if (c.get(Keys.DELAY) != null && (!(c.get(Keys.DELAY) instanceof Number dl) || dl.doubleValue() < 0 || dl.doubleValue() > 60)) return "delay is 0 to 60 s";
        if (c.get(TemplateKeys.EASING) != null && !List.of("linear", "ease", "ease-in", "ease-out", "ease-in-out").contains(Util.str(c, TemplateKeys.EASING))) return "easing is linear, ease, ease-in, ease-out or ease-in-out";
        if (c.get(Keys.LOOP) != null && !(c.get(Keys.LOOP) instanceof Boolean)) return "loop is true or false";
        if (c.get(Keys.AT) != null && !List.of("start", "end").contains(Util.str(c, Keys.AT))) return "at is start or end";
        return null;
    }

    static List<Object> allBlocks() {
        load();
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> b : builtinBlocks()) out.add(withTags(block(Util.str(b, Keys.ID))));
        for (String id : TemplateData.MY_BLOCKS.keySet()) { Map<String, Object> b = block(id); if (b != null) out.add(withTags(b)); }
        return out;
    }

    public static Map<String, Object> rawTemplate(String id) {
        load();
        for (Map<String, Object> t : builtinTemplates()) if (Util.str(t, Keys.ID).equals(id)) return t;
        return TemplateData.MY_TEMPLATES.get(id);
    }

    public static boolean isBuiltinTemplate(String id) { return builtinTemplates().stream().anyMatch(t -> Util.str(t, Keys.ID).equals(id)); }

    /** A template as the page sees it, with what it needs and whose it is. */
    public static Map<String, Object> template(String id) {
        Map<String, Object> t = rawTemplate(id);
        if (t == null) return null;
        Map<String, Object> o = new LinkedHashMap<>(t);
        o.remove(Keys._V); o.remove(Keys._AT);
        if (!o.containsKey(Keys.SETTINGS)) o.put(Keys.SETTINGS, Util.obj());
        o.put(Keys.BUILTIN, isBuiltinTemplate(id));
        o.put(Keys.NEEDS, TemplateNeeds.needs(t));
        o.put(Keys.INSTRUCTIONS, (TemplateSpec.specText(TemplateSpec.slotsSpec(t, Util.obj(), Util.obj())) + "\n" + TemplateElements.elementsText(TemplateElements.elementsSpec(t.get(Keys.ELEMENTS)))).strip());   // what a renderer or a model follows
        if (Util.truthy(t, TemplateKeys.INSTRUCTIONS_OWN)) o.put(Keys.INSTRUCTIONS, Util.str(t, TemplateKeys.INSTRUCTIONS_OWN) + "\n\n" + Util.str(o, Keys.INSTRUCTIONS));   // the owner's words first
        return o;
    }

    public static List<Object> allTemplates() {
        load();
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> t : builtinTemplates()) out.add(withTags(template(Util.str(t, Keys.ID))));
        for (String id : TemplateData.MY_TEMPLATES.keySet()) out.add(withTags(template(id)));
        return out;
    }

    /** For /state: the kinds of block, every block and every template. */
    public static Map<String, Object> out() {
        load();
        return Util.obj(TemplateKeys.KINDS, kindsFile.get(TemplateKeys.KINDS), Keys.BLOCKS, allBlocks(), Keys.TEMPLATES, allTemplates());
    }
}
