package pixelstudios.catalog;

import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.util.Keys;
import pixelstudios.catalog.Story;
import pixelstudios.catalog.Transparency;
import pixelstudios.store.Store;
import pixelstudios.config.Config;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Variants (2026-12-03, owner): versions of the same picture in Catalog → Images: a character's royal outfit or battle
 * armour, a lamp on or off, a palace by day or night, a picture without its background.
 *
 * <p>On the image: {@code variant_id} and {@code variant_name} name its own drawing (the <b>default</b> variant: how it
 * is shown unless something picks another), and {@code variants: [{id: "v-…", name, file, source, created, transparent?,
 * rig?, moves?, cutout_by?, edited?, was?, description?, tags?}]} are the others, each a file of its own. Each has its
 * own description and tags (2026-12-03, owner: so agents can tell them apart); the default's are {@code
 * variant_description} and {@code variant_tags}. Movements: every variant plays the
 * image's movements, unless it has its own ({@code moves}, only when needed). A rigged image's variants are SVGs with at
 * least the default's parts (ps-head, ps-arm-l…), so its movements work on every one of them.
 *
 * <p>Who picks one: a card ({@code variant} on a video's or project's image card: its picture is that variant's copy),
 * and a scene ({@code images.variants: {"place" | "characters.<n>" | "things.<n>": {use?: <variant id>, switch?: [{to,
 * when, offset?}]}}}: the one it shows, and the moments it changes to another, as a cast action's moments).
 *
 * <p>Routes (under the lock): {@code POST /images/<id>/variants {name, svg}} (drawn on the desk),
 * {@code POST /images/<id>/variants/upload?name=} (a file), {@code POST /images/<id>/variants/<vid> {name?, svg?,
 * moves?}}, {@code POST …/<vid>/default}, {@code DELETE …/<vid>} (into Recently deleted). The default's own id works
 * with these too (its name, drawing and the image's movements).
 */
public final class Variants {
    private Variants() {}

    public static final int MAX = 12;
    /** What is a version's own and moves with it when it becomes the default (model…: a 3D picture's, 2026-12-03). */
    public static final List<String> OWN = List.of("file", "rig", "transparent", "fit", "cropped", "edited", "model", "model_meta", "character_spec",
        "uncleaned", "cleaned", "cut_from");   // (2026-12-29) a cleaned cut-out's uncleaned file and its clean-up
    public static final String NO_BG = "No background";

    public static List<Map<String, Object>> list(Map<String, Object> img) { return Util.maps(img.get(Keys.VARIANTS)); }

    /** The other variant (not the default) with this id: the record itself; null if none. */
    public static Map<String, Object> byId(Map<String, Object> img, String id) {
        return list(img).stream().filter(x -> Util.str(x, Keys.ID).equals(id)).findFirst().orElse(null);
    }

    /** The default variant's id, given once. */
    public static String defaultId(Map<String, Object> img) {
        if (!Util.truthy(img, Keys.VARIANT_ID)) img.put(Keys.VARIANT_ID, Util.newId("v"));
        return Util.str(img, Keys.VARIANT_ID);
    }
    public static String defaultName(Map<String, Object> img) { return Util.truthy(img, Keys.VARIANT_NAME) ? Util.str(img, Keys.VARIANT_NAME) : "Default"; }

    /** A variant by id or name (any case), the default included, as {id, name, file, rig, moves, default}; null if none. */
    public static Map<String, Object> find(Map<String, Object> img, String idOrName) {
        if (img == null || idOrName == null || idOrName.isBlank()) return null;
        String k = idOrName.strip();
        if (k.equals(Util.str(img, Keys.VARIANT_ID)) || k.equalsIgnoreCase(defaultName(img)))
            return Util.obj(Keys.ID, defaultId(img), Keys.NAME, defaultName(img), Keys.FILE, Util.str(img, Keys.FILE), Keys.RIG, img.get(Keys.RIG), Keys.MOVES, img.get(Keys.MOVES), Keys.DEFAULT, true,
                    Keys.DESCRIPTION, Util.str(img, CatalogKeys.VARIANT_DESCRIPTION), Keys.TAGS, Util.list(img.get(CatalogKeys.VARIANT_TAGS)));
        for (Map<String, Object> v : list(img)) if (k.equals(Util.str(v, Keys.ID)) || k.equalsIgnoreCase(Util.str(v, Keys.NAME))) {
            Map<String, Object> o = new LinkedHashMap<>(v);
            o.put(Keys.DEFAULT, false);
            return o;
        }
        return null;
    }

    /** The Catalog image behind a scene's picture: a card's (its library) or the Catalog id itself; null if none. */
    public static Map<String, Object> imageOf(Map<String, Object> reel, String picId) {
        Map<String, Object> card = reel == null ? null : Story.item(reel, picId);
        if (card != null) return Store.IMAGES.get(Util.str(card, Keys.LIBRARY));
        return Store.IMAGES.get(picId);
    }

    /** The parts a rigged image's variant lacks (its default's ps-… parts not in this drawing). */
    static List<String> missing(Map<String, Object> img, List<?> have) {
        List<String> out = new ArrayList<>();
        for (Object p : Util.list(img.get(Keys.RIG))) if (have == null || !have.contains(p)) out.add(String.valueOf(p));
        return out;
    }

    /** For the page and agents: every variant with its url, and the parts it lacks (the default changed since). */
    static List<Object> out(Map<String, Object> img) {
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> v : list(img)) {
            Map<String, Object> o = new LinkedHashMap<>(v);
            o.put(Keys.URL, "user-data/" + Util.str(v, Keys.FILE));
            o.put(Keys.KIND, Util.str(v, Keys.FILE).toLowerCase(Locale.ROOT).endsWith(".svg") ? "svg" : "picture");
            List<String> miss = missing(img, Util.list(v.get(Keys.RIG)));
            if (!miss.isEmpty()) o.put(Keys.MISSING, miss);
            out.add(o);
        }
        return out;
    }

    /** Why a variant's description or tags can't be kept, or null (2026-12-03). */
    public static String detailsError(Map<String, Object> body) {
        if (body.containsKey(Keys.DESCRIPTION) && (!(body.get(Keys.DESCRIPTION) == null || body.get(Keys.DESCRIPTION) instanceof String) || Util.str(body, Keys.DESCRIPTION).length() > 1000))
            return "A variant's description is text of at most 1000 characters (what's different about it: the outfit, the light…).";
        if (body.containsKey(Keys.TAGS) && MediaDetails.tags(body.get(Keys.TAGS)) == null) return MediaDetails.TAGS_ERROR;
        return null;
    }
    /** Its description and tags as given (blank ones left out). */
    public static void applyDetails(Map<String, Object> to, Map<String, Object> body, String dk, String tk) {
        if (body.containsKey(Keys.DESCRIPTION)) { String d = Util.str(body, Keys.DESCRIPTION).strip(); if (d.isEmpty()) to.remove(dk); else to.put(dk, d); }
        if (body.containsKey(Keys.TAGS)) { List<Object> t = MediaDetails.tags(body.get(Keys.TAGS)); if (t == null || t.isEmpty()) to.remove(tk); else to.put(tk, t); }
    }

    public static String nameError(Map<String, Object> img, String name, String self) {
        String n = name == null ? "" : name.strip();
        if (n.isEmpty() || n.length() > 40) return "Give the variant a name of at most 40 characters (Royal outfit, Night, Lamp lit…).";
        if (!self.equals(Util.str(img, Keys.VARIANT_ID)) && n.equalsIgnoreCase(defaultName(img))) return "“" + n + "” is already a variant of this picture.";
        for (Map<String, Object> v : list(img)) if (!self.equals(Util.str(v, Keys.ID)) && n.equalsIgnoreCase(Util.str(v, Keys.NAME))) return "“" + n + "” is already a variant of this picture.";
        return null;
    }

    /** A free name: base, else "base 2"… */
    public static String freeName(Map<String, Object> img, String base) {
        for (int i = 1; ; i++) { String n = i == 1 ? base : base + " " + i; if (nameError(img, n, "") == null) return n; }
    }

    /** Why this drawing can't be a variant of a rigged image (it lacks parts), or null. */
    public static String rigError(Map<String, Object> img, String file) {
        if (Util.list(img.get(Keys.RIG)).isEmpty()) return null;
        if (!file.toLowerCase(Locale.ROOT).endsWith(".svg"))
            return "“" + Util.str(img, Keys.NAME) + "” is rigged (its parts move), so a variant must be an SVG drawing with the same parts (" + String.join(", ", missing(img, List.of())) + "), so its movements work on it too.";
        List<String> have;
        try { have = Images.rigParts(Files.readString(Config.ud().resolve(file))); } catch (IOException e) { have = List.of(); }
        List<String> miss = missing(img, have);
        return miss.isEmpty() ? null : "This drawing lacks parts the default has: " + String.join(", ", miss) + ". A rigged picture's variants keep its parts (ids ps-<part>), so its movements work on every variant; give them the same ids.";
    }

    /** A new variant from a file kept in user-data (moved into the image's folder already). Under the lock. */
    public static Map<String, Object> add(Map<String, Object> img, String name, String saved, String source) throws IOException {
        Map<String, Object> v = Util.obj(Keys.ID, Util.newId("v"), Keys.NAME, name.strip(), Keys.FILE, saved, Keys.SOURCE, source, Keys.CREATED, Util.stamp());
        Transparency.note(v, Config.ud().resolve(saved));
        if (saved.toLowerCase(Locale.ROOT).endsWith(".svg")) Images.noteRig(v, Config.ud().resolve(saved));
        defaultId(img);
        List<Object> vs = new ArrayList<>(Util.list(img.get(Keys.VARIANTS)));
        vs.add(v);
        img.put(Keys.VARIANTS, vs);
        save(img);
        return v;
    }

    public static void save(Map<String, Object> img) {
        img.put(Keys.UPDATED, Util.stamp());
        MediaStore.saveImageAndIndex(img);
    }

    // ------------------------------------------------------------ routes



    /** Recently deleted → back: the variant joins its picture again (when the picture is still there). */
    public static void restore(Map<String, Object> meta) {
        Map<String, Object> img = Store.IMAGES.get(Util.str(meta, Keys.IMAGE)), v = Util.map(meta.get(Keys.VARIANT));
        if (img == null || v.isEmpty()) return;
        List<Object> vs = new ArrayList<>(Util.list(img.get(Keys.VARIANTS)));
        if (vs.stream().anyMatch(o -> Util.str(Util.map(o), Keys.ID).equals(Util.str(v, Keys.ID)))) return;
        if (nameError(img, Util.str(v, Keys.NAME), "") != null) v.put(Keys.NAME, freeName(img, Util.str(v, Keys.NAME)));
        vs.add(v);
        img.put(Keys.VARIANTS, vs);
        defaultId(img);
        save(img);
    }

    // ------------------------------------------------------------ what scenes and cards pick

    public static final java.util.regex.Pattern KEY = java.util.regex.Pattern.compile("place|all|characters\\.\\d{1,2}|things\\.\\d{1,2}");   // all: the whole scene (by name)
    static final List<String> STYLES = List.of("cut", "fade", "flash");
    static final int MAX_SWITCH = 6;

    /** The picture id at a scene slot ("place", "characters.1"…), or "". */
    public static String slotPic(Map<String, Object> images, String key) {
        if (key.equals("place")) return Util.str(images, Keys.PLACE);
        String[] kv = key.split("\\.");
        List<Object> l = Util.list(images.get(kv[0]));
        int i = Integer.parseInt(kv[1]);
        return i < l.size() ? String.valueOf(l.get(i)) : "";
    }

    /** Why a scene's variants can't be used, or null: {key: {use?, switch?: [{to, when, offset?}]}}; with a video, each
     *  variant must be one of the picture's (by id). */
    public static String sceneError(Map<String, Object> images, Map<String, Object> reel) {
        Object val = images.get(Keys.VARIANTS);
        if (val == null) return null;
        if (!(val instanceof Map)) return "variants must be {place | characters.<n> | things.<n> | all: {use?, switch?}}";
        for (var e : Util.map(val).entrySet()) {
            String key = e.getKey();
            if (!KEY.matcher(key).matches()) return "variants: no picture '" + key + "' (place, characters.<n>, things.<n>, or all for the whole scene)";
            if (e.getValue() == null) continue;
            if (!(e.getValue() instanceof Map)) return "variants → " + key + " is {use?: <variant id>, switch?: [{to, when, offset?}]}";
            Map<String, Object> s = Util.map(e.getValue());
            for (String k : s.keySet()) if (!List.of("use", "switch").contains(k)) return "variants → " + key + " has use and switch, not '" + k + "'";
            List<String> named = new ArrayList<>();
            boolean all = key.equals("all");
            if (all && s.get(Keys.USE) != null) return "variants → all has only switch (the whole scene changes at moments; pick each picture's own with its key)";
            if (s.get(Keys.USE) != null) { if (!(s.get(Keys.USE) instanceof String)) return "variants → " + key + " → use is a variant's id"; named.add(Util.str(s, Keys.USE)); }
            if (s.get(Keys.SWITCH) != null) {
                if (!(s.get(Keys.SWITCH) instanceof List) || Util.list(s.get(Keys.SWITCH)).size() > MAX_SWITCH) return "variants → " + key + " → switch is a list of at most " + MAX_SWITCH + " {to, when, offset?}";
                for (Object o : Util.list(s.get(Keys.SWITCH))) {
                    if (!(o instanceof Map)) return "variants → " + key + " → each switch is {to, when, offset?}";
                    Map<String, Object> w = Util.map(o);
                    for (String k : w.keySet()) if (!List.of("to", "when", "offset", "style", "duration").contains(k)) return "a variant switch has to, when, offset, style and duration";
                    if (!(w.get(Keys.TO) instanceof String) || Util.str(w, Keys.TO).isBlank() || Util.str(w, Keys.TO).length() > 40) return all ? "a whole-scene switch's to is a variant's name (every picture with a variant of that name changes)" : "a variant switch's to is a variant's id";
                    if (w.get(Keys.STYLE) != null && !STYLES.contains(Util.str(w, Keys.STYLE))) return "a variant switch's style is cut, fade or flash";
                    if (w.get(Keys.DURATION) != null && (!(w.get(Keys.DURATION) instanceof Number dn) || dn.doubleValue() < 0.1 || dn.doubleValue() > 5)) return "a variant switch's duration is 0.1–5 s (how long a fade or flash takes)";
                    if (!SoundMoments.SFX_WHEN.matcher(Util.str(w, Keys.WHEN)).matches()) return "a variant switch's when is a moment like a sound's: start, end, text, word:<n>, in:characters.<n>, action:characters.<n>.<k>…";
                    if (w.get(Keys.OFFSET) != null && (!(w.get(Keys.OFFSET) instanceof Number n) || n.doubleValue() < -5 || n.doubleValue() > 30)) return "a variant switch's offset is -5–30 s";
                    named.add(Util.str(w, Keys.TO));
                }
            }
            if (reel == null || named.isEmpty() || all) continue;
            String pic = slotPic(images, key);
            if (pic.isEmpty()) return "variants → " + key + ": the scene has no picture there";
            Map<String, Object> img = imageOf(reel, pic);
            for (String vid : named) {
                Map<String, Object> f = img == null ? null : find(img, vid);
                if (f == null || !Util.str(f, Keys.ID).equals(vid)) return "variants → " + key + ": '" + vid + "' isn't a variant of " + (img == null ? "that picture (it isn't one of your images, so it has none)" : "“" + Util.str(img, Keys.NAME) + "”" + variantsHint(img));
            }
        }
        return null;
    }

    public static String variantsHint(Map<String, Object> img) {
        List<String> all = new ArrayList<>(List.of(defaultName(img) + " (" + defaultId(img) + ")"));
        for (Map<String, Object> v : list(img)) all.add(Util.str(v, Keys.NAME) + " (" + Util.str(v, Keys.ID) + ")");
        return " (its variants: " + String.join(", ", all) + ")";
    }

    // ------------------------------------------------------------ the pictures without their background, made before (once)



}
