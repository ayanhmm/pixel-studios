package pixelstudios.catalog;

import pixelstudios.catalog.Story;
import pixelstudios.catalog.Transparency;
import pixelstudios.store.Store;
import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Variants (2026-12-03, Ayan): versions of the same picture in Catalog → Images: a character's royal outfit or battle
 * armour, a lamp on or off, a palace by day or night, a picture without its background.
 *
 * <p>On the image: {@code variant_id} and {@code variant_name} name its own drawing (the <b>default</b> variant: how it
 * is shown unless something picks another), and {@code variants: [{id: "v-…", name, file, source, created, transparent?,
 * rig?, moves?, cutout_by?, edited?, was?, description?, tags?}]} are the others, each a file of its own. Each has its
 * own description and tags (2026-12-03, Ayan: so agents can tell them apart); the default's are {@code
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
    public static final List<String> OWN = List.of("file", "rig", "transparent", "fit", "cropped", "edited", "model", "model_meta", "character_spec");
    public static final String NO_BG = "No background";

    public static List<Map<String, Object>> list(Map<String, Object> img) { return U.maps(img.get("variants")); }

    /** The other variant (not the default) with this id: the record itself; null if none. */
    public static Map<String, Object> byId(Map<String, Object> img, String id) {
        return list(img).stream().filter(x -> U.str(x, "id").equals(id)).findFirst().orElse(null);
    }

    /** The default variant's id, given once. */
    public static String defaultId(Map<String, Object> img) {
        if (!U.truthy(img, "variant_id")) img.put("variant_id", U.newId("v"));
        return U.str(img, "variant_id");
    }
    public static String defaultName(Map<String, Object> img) { return U.truthy(img, "variant_name") ? U.str(img, "variant_name") : "Default"; }

    /** A variant by id or name (any case), the default included, as {id, name, file, rig, moves, default}; null if none. */
    public static Map<String, Object> find(Map<String, Object> img, String idOrName) {
        if (img == null || idOrName == null || idOrName.isBlank()) return null;
        String k = idOrName.strip();
        if (k.equals(U.str(img, "variant_id")) || k.equalsIgnoreCase(defaultName(img)))
            return U.obj("id", defaultId(img), "name", defaultName(img), "file", U.str(img, "file"), "rig", img.get("rig"), "moves", img.get("moves"), "default", true,
                    "description", U.str(img, "variant_description"), "tags", U.list(img.get("variant_tags")));
        for (Map<String, Object> v : list(img)) if (k.equals(U.str(v, "id")) || k.equalsIgnoreCase(U.str(v, "name"))) {
            Map<String, Object> o = new LinkedHashMap<>(v);
            o.put("default", false);
            return o;
        }
        return null;
    }

    /** The Catalog image behind a scene's picture: a card's (its library) or the Catalog id itself; null if none. */
    public static Map<String, Object> imageOf(Map<String, Object> reel, String picId) {
        Map<String, Object> card = reel == null ? null : Story.item(reel, picId);
        if (card != null) return Store.IMAGES.get(U.str(card, "library"));
        return Store.IMAGES.get(picId);
    }

    /** The parts a rigged image's variant lacks (its default's ps-… parts not in this drawing). */
    static List<String> missing(Map<String, Object> img, List<?> have) {
        List<String> out = new ArrayList<>();
        for (Object p : U.list(img.get("rig"))) if (have == null || !have.contains(p)) out.add(String.valueOf(p));
        return out;
    }

    /** For the page and agents: every variant with its url, and the parts it lacks (the default changed since). */
    static List<Object> out(Map<String, Object> img) {
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> v : list(img)) {
            Map<String, Object> o = new LinkedHashMap<>(v);
            o.put("url", "user-data/" + U.str(v, "file"));
            o.put("kind", U.str(v, "file").toLowerCase(Locale.ROOT).endsWith(".svg") ? "svg" : "picture");
            List<String> miss = missing(img, U.list(v.get("rig")));
            if (!miss.isEmpty()) o.put("missing", miss);
            out.add(o);
        }
        return out;
    }

    /** Why a variant's description or tags can't be kept, or null (2026-12-03). */
    public static String detailsError(Map<String, Object> body) {
        if (body.containsKey("description") && (!(body.get("description") == null || body.get("description") instanceof String) || U.str(body, "description").length() > 1000))
            return "A variant's description is text of at most 1000 characters (what's different about it: the outfit, the light…).";
        if (body.containsKey("tags") && MediaDetails.tags(body.get("tags")) == null) return MediaDetails.TAGS_ERROR;
        return null;
    }
    /** Its description and tags as given (blank ones left out). */
    public static void applyDetails(Map<String, Object> to, Map<String, Object> body, String dk, String tk) {
        if (body.containsKey("description")) { String d = U.str(body, "description").strip(); if (d.isEmpty()) to.remove(dk); else to.put(dk, d); }
        if (body.containsKey("tags")) { List<Object> t = MediaDetails.tags(body.get("tags")); if (t == null || t.isEmpty()) to.remove(tk); else to.put(tk, t); }
    }

    public static String nameError(Map<String, Object> img, String name, String self) {
        String n = name == null ? "" : name.strip();
        if (n.isEmpty() || n.length() > 40) return "Give the variant a name of at most 40 characters (Royal outfit, Night, Lamp lit…).";
        if (!self.equals(U.str(img, "variant_id")) && n.equalsIgnoreCase(defaultName(img))) return "“" + n + "” is already a variant of this picture.";
        for (Map<String, Object> v : list(img)) if (!self.equals(U.str(v, "id")) && n.equalsIgnoreCase(U.str(v, "name"))) return "“" + n + "” is already a variant of this picture.";
        return null;
    }

    /** A free name: base, else "base 2"… */
    public static String freeName(Map<String, Object> img, String base) {
        for (int i = 1; ; i++) { String n = i == 1 ? base : base + " " + i; if (nameError(img, n, "") == null) return n; }
    }

    /** Why this drawing can't be a variant of a rigged image (it lacks parts), or null. */
    public static String rigError(Map<String, Object> img, String file) {
        if (U.list(img.get("rig")).isEmpty()) return null;
        if (!file.toLowerCase(Locale.ROOT).endsWith(".svg"))
            return "“" + U.str(img, "name") + "” is rigged (its parts move), so a variant must be an SVG drawing with the same parts (" + String.join(", ", missing(img, List.of())) + "), so its movements work on it too.";
        List<String> have;
        try { have = Images.rigParts(Files.readString(Config.UD.resolve(file))); } catch (IOException e) { have = List.of(); }
        List<String> miss = missing(img, have);
        return miss.isEmpty() ? null : "This drawing lacks parts the default has: " + String.join(", ", miss) + ". A rigged picture's variants keep its parts (ids ps-<part>), so its movements work on every variant; give them the same ids.";
    }

    /** A new variant from a file kept in user-data (moved into the image's folder already). Under the lock. */
    public static Map<String, Object> add(Map<String, Object> img, String name, String saved, String source) throws IOException {
        Map<String, Object> v = U.obj("id", U.newId("v"), "name", name.strip(), "file", saved, "source", source, "created", U.stamp());
        Transparency.note(v, Config.UD.resolve(saved));
        if (saved.toLowerCase(Locale.ROOT).endsWith(".svg")) Images.noteRig(v, Config.UD.resolve(saved));
        defaultId(img);
        List<Object> vs = new ArrayList<>(U.list(img.get("variants")));
        vs.add(v);
        img.put("variants", vs);
        save(img);
        return v;
    }

    public static void save(Map<String, Object> img) {
        img.put("updated", U.stamp());
        MediaStore.saveImageAndIndex(img);
    }

    // ------------------------------------------------------------ routes



    /** Recently deleted → back: the variant joins its picture again (when the picture is still there). */
    public static void restore(Map<String, Object> meta) {
        Map<String, Object> img = Store.IMAGES.get(U.str(meta, "image")), v = U.map(meta.get("variant"));
        if (img == null || v.isEmpty()) return;
        List<Object> vs = new ArrayList<>(U.list(img.get("variants")));
        if (vs.stream().anyMatch(o -> U.str(U.map(o), "id").equals(U.str(v, "id")))) return;
        if (nameError(img, U.str(v, "name"), "") != null) v.put("name", freeName(img, U.str(v, "name")));
        vs.add(v);
        img.put("variants", vs);
        defaultId(img);
        save(img);
    }

    // ------------------------------------------------------------ what scenes and cards pick

    public static final java.util.regex.Pattern KEY = java.util.regex.Pattern.compile("place|all|characters\\.\\d{1,2}|things\\.\\d{1,2}");   // all: the whole scene (by name)
    static final List<String> STYLES = List.of("cut", "fade", "flash");
    static final int MAX_SWITCH = 6;

    /** The picture id at a scene slot ("place", "characters.1"…), or "". */
    public static String slotPic(Map<String, Object> images, String key) {
        if (key.equals("place")) return U.str(images, "place");
        String[] kv = key.split("\\.");
        List<Object> l = U.list(images.get(kv[0]));
        int i = Integer.parseInt(kv[1]);
        return i < l.size() ? String.valueOf(l.get(i)) : "";
    }

    /** Why a scene's variants can't be used, or null: {key: {use?, switch?: [{to, when, offset?}]}}; with a video, each
     *  variant must be one of the picture's (by id). */
    public static String sceneError(Map<String, Object> images, Map<String, Object> reel) {
        Object val = images.get("variants");
        if (val == null) return null;
        if (!(val instanceof Map)) return "variants must be {place | characters.<n> | things.<n> | all: {use?, switch?}}";
        for (var e : U.map(val).entrySet()) {
            String key = e.getKey();
            if (!KEY.matcher(key).matches()) return "variants: no picture '" + key + "' (place, characters.<n>, things.<n>, or all for the whole scene)";
            if (e.getValue() == null) continue;
            if (!(e.getValue() instanceof Map)) return "variants → " + key + " is {use?: <variant id>, switch?: [{to, when, offset?}]}";
            Map<String, Object> s = U.map(e.getValue());
            for (String k : s.keySet()) if (!List.of("use", "switch").contains(k)) return "variants → " + key + " has use and switch, not '" + k + "'";
            List<String> named = new ArrayList<>();
            boolean all = key.equals("all");
            if (all && s.get("use") != null) return "variants → all has only switch (the whole scene changes at moments; pick each picture's own with its key)";
            if (s.get("use") != null) { if (!(s.get("use") instanceof String)) return "variants → " + key + " → use is a variant's id"; named.add(U.str(s, "use")); }
            if (s.get("switch") != null) {
                if (!(s.get("switch") instanceof List) || U.list(s.get("switch")).size() > MAX_SWITCH) return "variants → " + key + " → switch is a list of at most " + MAX_SWITCH + " {to, when, offset?}";
                for (Object o : U.list(s.get("switch"))) {
                    if (!(o instanceof Map)) return "variants → " + key + " → each switch is {to, when, offset?}";
                    Map<String, Object> w = U.map(o);
                    for (String k : w.keySet()) if (!List.of("to", "when", "offset", "style", "duration").contains(k)) return "a variant switch has to, when, offset, style and duration";
                    if (!(w.get("to") instanceof String) || U.str(w, "to").isBlank() || U.str(w, "to").length() > 40) return all ? "a whole-scene switch's to is a variant's name (every picture with a variant of that name changes)" : "a variant switch's to is a variant's id";
                    if (w.get("style") != null && !STYLES.contains(U.str(w, "style"))) return "a variant switch's style is cut, fade or flash";
                    if (w.get("duration") != null && (!(w.get("duration") instanceof Number dn) || dn.doubleValue() < 0.1 || dn.doubleValue() > 5)) return "a variant switch's duration is 0.1–5 s (how long a fade or flash takes)";
                    if (!SoundMoments.SFX_WHEN.matcher(U.str(w, "when")).matches()) return "a variant switch's when is a moment like a sound's: start, end, text, word:<n>, in:characters.<n>, action:characters.<n>.<k>…";
                    if (w.get("offset") != null && (!(w.get("offset") instanceof Number n) || n.doubleValue() < -5 || n.doubleValue() > 30)) return "a variant switch's offset is -5–30 s";
                    named.add(U.str(w, "to"));
                }
            }
            if (reel == null || named.isEmpty() || all) continue;
            String pic = slotPic(images, key);
            if (pic.isEmpty()) return "variants → " + key + ": the scene has no picture there";
            Map<String, Object> img = imageOf(reel, pic);
            for (String vid : named) {
                Map<String, Object> f = img == null ? null : find(img, vid);
                if (f == null || !U.str(f, "id").equals(vid)) return "variants → " + key + ": '" + vid + "' isn't a variant of " + (img == null ? "that picture (it isn't one of your images, so it has none)" : "“" + U.str(img, "name") + "”" + variantsHint(img));
            }
        }
        return null;
    }

    public static String variantsHint(Map<String, Object> img) {
        List<String> all = new ArrayList<>(List.of(defaultName(img) + " (" + defaultId(img) + ")"));
        for (Map<String, Object> v : list(img)) all.add(U.str(v, "name") + " (" + U.str(v, "id") + ")");
        return " (its variants: " + String.join(", ", all) + ")";
    }

    // ------------------------------------------------------------ the pictures without their background, made before (once)



}
