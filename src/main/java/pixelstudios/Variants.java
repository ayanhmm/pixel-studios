package pixelstudios;

import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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
final class Variants {
    private Variants() {}

    static final int MAX = 12;
    /** What is a version's own and moves with it when it becomes the default (model…: a 3D picture's, 2026-12-03). */
    static final List<String> OWN = List.of("file", "rig", "transparent", "fit", "cropped", "edited", "model", "model_meta", "character_spec");
    static final String NO_BG = "No background";

    static List<Map<String, Object>> list(Map<String, Object> img) { return U.maps(img.get("variants")); }

    /** The other variant (not the default) with this id: the record itself; null if none. */
    static Map<String, Object> byId(Map<String, Object> img, String id) {
        return list(img).stream().filter(x -> U.str(x, "id").equals(id)).findFirst().orElse(null);
    }

    /** The default variant's id, given once. */
    static String defaultId(Map<String, Object> img) {
        if (!U.truthy(img, "variant_id")) img.put("variant_id", U.newId("v"));
        return U.str(img, "variant_id");
    }
    static String defaultName(Map<String, Object> img) { return U.truthy(img, "variant_name") ? U.str(img, "variant_name") : "Default"; }

    /** A variant by id or name (any case), the default included, as {id, name, file, rig, moves, default}; null if none. */
    static Map<String, Object> find(Map<String, Object> img, String idOrName) {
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
    static Map<String, Object> imageOf(Map<String, Object> reel, String picId) {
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
    static String detailsError(Map<String, Object> body) {
        if (body.containsKey("description") && (!(body.get("description") == null || body.get("description") instanceof String) || U.str(body, "description").length() > 1000))
            return "A variant's description is text of at most 1000 characters (what's different about it: the outfit, the light…).";
        if (body.containsKey("tags") && MediaDetails.tags(body.get("tags")) == null) return MediaDetails.TAGS_ERROR;
        return null;
    }
    /** Its description and tags as given (blank ones left out). */
    static void applyDetails(Map<String, Object> to, Map<String, Object> body, String dk, String tk) {
        if (body.containsKey("description")) { String d = U.str(body, "description").strip(); if (d.isEmpty()) to.remove(dk); else to.put(dk, d); }
        if (body.containsKey("tags")) { List<Object> t = MediaDetails.tags(body.get("tags")); if (t == null || t.isEmpty()) to.remove(tk); else to.put(tk, t); }
    }

    static String nameError(Map<String, Object> img, String name, String self) {
        String n = name == null ? "" : name.strip();
        if (n.isEmpty() || n.length() > 40) return "Give the variant a name of at most 40 characters (Royal outfit, Night, Lamp lit…).";
        if (!self.equals(U.str(img, "variant_id")) && n.equalsIgnoreCase(defaultName(img))) return "“" + n + "” is already a variant of this picture.";
        for (Map<String, Object> v : list(img)) if (!self.equals(U.str(v, "id")) && n.equalsIgnoreCase(U.str(v, "name"))) return "“" + n + "” is already a variant of this picture.";
        return null;
    }

    /** A free name: base, else "base 2"… */
    static String freeName(Map<String, Object> img, String base) {
        for (int i = 1; ; i++) { String n = i == 1 ? base : base + " " + i; if (nameError(img, n, "") == null) return n; }
    }

    /** Why this drawing can't be a variant of a rigged image (it lacks parts), or null. */
    static String rigError(Map<String, Object> img, String file) {
        if (U.list(img.get("rig")).isEmpty()) return null;
        if (!file.toLowerCase(Locale.ROOT).endsWith(".svg"))
            return "“" + U.str(img, "name") + "” is rigged (its parts move), so a variant must be an SVG drawing with the same parts (" + String.join(", ", missing(img, List.of())) + "), so its movements work on it too.";
        List<String> have;
        try { have = Images.rigParts(Files.readString(Config.UD.resolve(file))); } catch (IOException e) { have = List.of(); }
        List<String> miss = missing(img, have);
        return miss.isEmpty() ? null : "This drawing lacks parts the default has: " + String.join(", ", miss) + ". A rigged picture's variants keep its parts (ids ps-<part>), so its movements work on every variant; give them the same ids.";
    }

    /** A new variant from a file kept in user-data (moved into the image's folder already). Under the lock. */
    static Map<String, Object> add(Map<String, Object> img, String name, String saved, String source) throws IOException {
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

    static void save(Map<String, Object> img) {
        img.put("updated", U.stamp());
        MediaStore.saveImageAndIndex(img);
    }

    // ------------------------------------------------------------ routes

    static Api.Resp route(Api.Req q) throws IOException {
        List<String> p = q.parts();
        if (p.size() < 3 || !p.get(0).equals("images") || !p.get(2).equals("variants")) return null;
        Map<String, Object> img = Store.IMAGES.get(p.get(1));
        if (img == null) return Api.Resp.err(404, "No such picture.");
        if (U.truthy(img, "lottie")) return Api.Resp.err(400, "An animation has no variants: add each look as a picture of its own.");
        Map<String, Object> body = q.body();
        if (p.size() == 3 && q.method().equals("POST")) {   // drawn on the desk (or pasted SVG code)
            String bad = nameError(img, U.str(body, "name"), "");
            if (bad == null) bad = detailsError(body);
            if (bad != null) return Api.Resp.err(400, bad);
            if (list(img).size() >= MAX) return Api.Resp.err(400, "At most " + MAX + " variants a picture.");
            String saved;
            try { saved = Images.saveSvg(Layout.dir("images").resolve("library"), U.str(body, "svg"), U.str(img, "name") + " " + U.str(body, "name").strip()); }
            catch (IllegalArgumentException x) { return Api.Resp.err(400, x.getMessage()); }
            String rb = rigError(img, saved);
            if (rb != null) { U.deleteQuietly(Config.UD.resolve(saved)); return Api.Resp.err(400, rb); }
            Map<String, Object> nv = add(img, U.str(body, "name"), saved, "drawn");
            applyDetails(nv, body, "description", "tags");
            save(img);
            return Api.Resp.ok(Library.imageOut(img));
        }
        if (p.size() == 4 && p.get(3).equals("upload") && q.method().equals("POST")) {   // a file from the Mac
            if (q.upload() == null || !Images.EXT.contains(Main.ext(Path.of(q.filename())))) return Api.Resp.err(400, "Choose a picture.");
            String name = q.query().getOrDefault("name", "").strip();
            if (name.isEmpty()) name = U.stem(Path.of(q.filename()).getFileName().toString());
            String bad = nameError(img, name, "");
            if (bad != null) return Api.Resp.err(400, bad);
            if (list(img).size() >= MAX) return Api.Resp.err(400, "At most " + MAX + " variants a picture.");
            String saved;
            try { saved = Images.save(q.upload(), q.filename(), "library", U.str(img, "name") + " " + name, 2048); }
            catch (IllegalArgumentException x) { return Api.Resp.err(400, x.getMessage()); }
            String rb = rigError(img, saved);
            if (rb != null) { U.deleteQuietly(Config.UD.resolve(saved)); return Api.Resp.err(400, rb); }
            Map<String, Object> nv = add(img, name, saved, "upload");
            Map<String, Object> qd = new LinkedHashMap<>();   // ?description= and ?tags= (2026-12-03)
            if (q.query().containsKey("description")) qd.put("description", q.query().get("description"));
            if (q.query().containsKey("tags")) qd.put("tags", q.query().get("tags"));
            if (detailsError(qd) == null) { applyDetails(nv, qd, "description", "tags"); save(img); }
            return Api.Resp.ok(Library.imageOut(img));
        }
        if (p.size() < 4) return null;
        String vid = p.get(3);
        boolean isDefault = vid.equals(U.str(img, "variant_id")) || vid.equals("default");   // (the page names the default "default" before it has an id)
        Map<String, Object> v = isDefault ? null : byId(img, vid);
        if (!isDefault && v == null) return Api.Resp.err(404, "No such variant of “" + U.str(img, "name") + "”.");
        if (p.size() == 5 && p.get(4).equals("default") && q.method().equals("POST")) return makeDefault(img, v);
        if (p.size() != 4) return null;
        if (q.method().equals("DELETE")) {
            if (isDefault) return Api.Resp.err(400, "The default variant is the picture itself: make another one the default first, or delete the whole picture.");
            List<String> users = MediaStore.usesOf(vid, U.str(img, "id"), false);   // (code review 2026-12-08 #10) not while a scene or template switches to it
            if (!users.isEmpty()) return Api.Resp.err(400, MediaStore.inUse(users));
            List<Object> vs = new ArrayList<>(U.list(img.get("variants")));
            vs.removeIf(o -> U.str(U.map(o), "id").equals(vid));
            if (vs.isEmpty()) img.remove("variants"); else img.put("variants", vs);
            List<Path> gone = new ArrayList<>(List.of(Config.UD.resolve(U.str(v, "file"))));
            if (U.truthy(v, "model")) gone.add(Config.UD.resolve(U.str(v, "model")));
            Bin.put("variant", U.str(img, "name") + " – " + U.str(v, "name"), gone, U.obj("image", U.str(img, "id"), "variant", new LinkedHashMap<>(v)));
            save(img);
            return Api.Resp.ok(Library.imageOut(img));
        }
        if (!q.method().equals("POST")) return null;
        if (body.containsKey("name")) {
            String bad = nameError(img, U.str(body, "name"), vid);
            if (bad != null) return Api.Resp.err(400, bad);
        }
        if (body.containsKey("moves") && body.get("moves") != null) {
            Map<String, Object> shown = isDefault || Movements.pictureType(v).isEmpty() ? img : v;
            String bad = LibraryRigs.movesError(body.get("moves"), Movements.pictureType(shown));
            if (bad != null) return Api.Resp.err(400, bad);
        }
        String badDetails = detailsError(body);
        if (badDetails != null) return Api.Resp.err(400, badDetails);
        if (body.containsKey("svg")) {   // its drawing changed on the desk
            Map<String, Object> target = isDefault ? img : v;
            if (!U.str(target, "file").toLowerCase(Locale.ROOT).endsWith(".svg") || !U.str(target, "file").startsWith("media/images/library/"))
                return Api.Resp.err(400, "Only an SVG variant can be changed on the drawing desk.");
            if (!isDefault) {   // checked before it replaces the old drawing
                Path tmp = Files.createTempFile(Layout.dir("images").resolve("library"), "variant-check-", ".svg");
                try {
                    Files.writeString(tmp, U.str(body, "svg"));
                    String rb = rigError(img, Store.udRel(tmp));
                    if (rb != null) return Api.Resp.err(400, rb);
                } finally { U.deleteQuietly(tmp); }
            }
            try { Images.replaceSvg(target, U.str(body, "svg")); }
            catch (IllegalArgumentException x) { return Api.Resp.err(400, x.getMessage()); }
            Images.noteRig(target, Config.UD.resolve(U.str(target, "file")));
            if (isDefault) LibraryRigs.syncRig(img);
            Transparency.note(target, Config.UD.resolve(U.str(target, "file")));
        }
        applyDetails(isDefault ? img : v, body, isDefault ? "variant_description" : "description", isDefault ? "variant_tags" : "tags");
        if (isDefault) {
            if (body.containsKey("name")) img.put("variant_name", U.str(body, "name").strip());
            if (body.containsKey("moves")) {
                if (body.get("moves") == null) img.remove("moves"); else img.put("moves", U.clean(U.map(body.get("moves"))));
            }
        } else {
            if (body.containsKey("name")) v.put("name", U.str(body, "name").strip());
            if (body.containsKey("moves")) {   // its own movements (null: it plays the image's again)
                Map<String, Object> mv = U.map(body.get("moves"));
                if (body.get("moves") == null || (U.map(mv.get("moves")).isEmpty() && U.list(mv.get("custom")).isEmpty() && mv.get("pose") == null)) v.remove("moves");   // (a pose alone is kept, 2026-12-09)
                else v.put("moves", U.clean(mv));
            }
        }
        defaultId(img);
        save(img);
        return Api.Resp.ok(Library.imageOut(img));
    }

    /** Another variant becomes the default (the picture as it's shown): their drawings, names and ids change places; a
     *  variant's own movements become the image's, and the old default keeps the ones it played. */
    static Api.Resp makeDefault(Map<String, Object> img, Map<String, Object> v) {
        if (v == null) return Api.Resp.ok(Library.imageOut(img));   // already the default
        if (!U.list(img.get("rig")).isEmpty() || !U.list(v.get("rig")).isEmpty()) {   // a rigged one: every other variant must keep the new default's parts
            List<Object> need = U.list(v.get("rig"));
            List<String> lacking = new ArrayList<>();
            List<Map<String, Object>> others = new ArrayList<>();
            others.add(U.obj("name", defaultName(img), "rig", img.get("rig")));
            for (Map<String, Object> x : list(img)) if (x != v) others.add(x);
            for (Map<String, Object> x : others) for (Object part : need) if (!U.list(x.get("rig")).contains(part)) { lacking.add("“" + U.str(x, "name") + "”"); break; }
            if (!lacking.isEmpty()) return Api.Resp.err(400, "“" + U.str(v, "name") + "” has parts that " + String.join(", ", lacking) + " lack, so it can't be the default: the default's parts must be in every variant. Add those parts to them on the desk first.");
        }
        Map<String, Object> was = new LinkedHashMap<>();
        for (String k : OWN) { if (img.get(k) != null) was.put(k, img.get(k)); img.remove(k); }
        for (String k : OWN) if (v.get(k) != null) img.put(k, v.get(k));
        Object source = v.get("source");
        if (U.truthy(v, "model") && source != null) img.put("source", source);   // a 3D version says where it came from itself
        Object shared = img.get("moves");
        if (v.get("moves") != null) {   // its own movements are the image's now; the old default keeps what it played
            img.put("moves", v.get("moves"));
            if (shared != null) was.put("moves", shared);
        }
        String oldId = defaultId(img), oldName = defaultName(img);
        Object oldDesc = img.remove("variant_description"), oldTags = img.remove("variant_tags");
        img.put("variant_id", U.str(v, "id"));
        img.put("variant_name", U.str(v, "name"));
        if (U.truthy(v, "description")) img.put("variant_description", v.get("description"));
        if (!U.list(v.get("tags")).isEmpty()) img.put("variant_tags", v.get("tags"));
        Map<String, Object> nv = new LinkedHashMap<>();
        nv.put("id", oldId);
        nv.put("name", oldName);
        if (oldDesc != null) nv.put("description", oldDesc);
        if (oldTags != null) nv.put("tags", oldTags);
        nv.putAll(was);
        nv.put("source", U.truthy(img, "source") ? U.str(img, "source") : "the picture's own");
        nv.put("created", U.truthy(img, "created") ? U.str(img, "created") : U.stamp());
        List<Object> vs = new ArrayList<>();
        for (Map<String, Object> x : list(img)) vs.add(x == v ? nv : x);
        img.put("variants", vs);
        LibraryRigs.syncRig(img);
        save(img);
        return Api.Resp.ok(Library.imageOut(img));
    }

    /** Recently deleted → back: the variant joins its picture again (when the picture is still there). */
    static void restore(Map<String, Object> meta) {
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

    static final java.util.regex.Pattern KEY = java.util.regex.Pattern.compile("place|all|characters\\.\\d{1,2}|things\\.\\d{1,2}");   // all: the whole scene (by name)
    static final List<String> STYLES = List.of("cut", "fade", "flash");
    static final int MAX_SWITCH = 6;

    /** The picture id at a scene slot ("place", "characters.1"…), or "". */
    static String slotPic(Map<String, Object> images, String key) {
        if (key.equals("place")) return U.str(images, "place");
        String[] kv = key.split("\\.");
        List<Object> l = U.list(images.get(kv[0]));
        int i = Integer.parseInt(kv[1]);
        return i < l.size() ? String.valueOf(l.get(i)) : "";
    }

    /** Why a scene's variants can't be used, or null: {key: {use?, switch?: [{to, when, offset?}]}}; with a video, each
     *  variant must be one of the picture's (by id). */
    static String sceneError(Map<String, Object> images, Map<String, Object> reel) {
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
                    if (!SceneElementFields.SFX_WHEN.matcher(U.str(w, "when")).matches()) return "a variant switch's when is a moment like a sound's: start, end, text, word:<n>, in:characters.<n>, action:characters.<n>.<k>…";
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

    static String variantsHint(Map<String, Object> img) {
        List<String> all = new ArrayList<>(List.of(defaultName(img) + " (" + defaultId(img) + ")"));
        for (Map<String, Object> v : list(img)) all.add(U.str(v, "name") + " (" + U.str(v, "id") + ")");
        return " (its variants: " + String.join(", ", all) + ")";
    }

    // ------------------------------------------------------------ the pictures without their background, made before (once)

    /** Cut-outs were hidden pictures of their own ({parent}); since 2026-12-03 they're a variant of their picture ("No
     *  background"). Each is moved once at start: its picture gets the variant (was: its old id), cards that used it
     *  use the picture with that variant, scenes that named it name the picture and pick that variant, and its record
     *  goes (its file is the variant's now). True when anything moved. Under the lock. */
    static boolean fromCutouts() {
        Map<String, String[]> moved = new LinkedHashMap<>();   // old id -> {picture id, variant id}
        for (Map<String, Object> x : new ArrayList<>(Store.IMAGES.values())) {
            Map<String, Object> parent = Store.IMAGES.get(U.str(x, "parent"));
            if (!U.truthy(x, "parent") || parent == null || U.truthy(parent, "parent")) continue;
            Map<String, Object> v = U.obj("id", U.newId("v"), "name", freeName(parent, NO_BG), "file", U.str(x, "file"), "source", U.str(x, "source"),
                    "created", U.truthy(x, "created") ? U.str(x, "created") : U.stamp(), "transparent", true, "was", U.str(x, "id"));
            if (U.truthy(x, "cutout_by")) v.put("cutout_by", U.str(x, "cutout_by"));
            defaultId(parent);
            List<Object> vs = new ArrayList<>(U.list(parent.get("variants")));
            vs.add(v);
            parent.put("variants", vs);
            MediaStore.saveImage(parent);
            Store.IMAGES.remove(U.str(x, "id"));
            U.deleteQuietly(Library.imageDir().resolve(U.str(x, "id") + ".json"));
            moved.put(U.str(x, "id"), new String[]{U.str(parent, "id"), U.str(v, "id")});
        }
        if (moved.isEmpty()) return false;
        for (Map<String, Object> o : new ArrayList<>(Store.PROJECTS.values())) if (remapCards(o, moved)) StoreSaves.saveProject(o);
        for (Map<String, Object> r : new ArrayList<>(Store.REELS.values())) {
            boolean changed = remapCards(r, moved);
            for (Map<String, Object> c : U.maps(r.get("clips"))) if (remapClip(c, moved)) StoreSaves.saveClip(r, c);
            if (changed) StoreSaves.saveReel(r);
        }
        MediaStore.writeIndex();
        System.out.println("Variants: " + moved.size() + " picture(s) without their background became a variant of their picture.");
        return true;
    }

    private static boolean remapCards(Map<String, Object> owner, Map<String, String[]> moved) {
        boolean changed = false;
        for (Map<String, Object> card : U.maps(owner.get("images"))) {
            String[] to = moved.get(U.str(card, "library"));
            if (to == null) continue;
            card.put("library", to[0]);
            card.put("variant", to[1]);
            changed = true;
        }
        for (Map<String, Object> el : U.maps(owner.get("elements"))) {
            String[] to = moved.get(U.str(el, "image"));
            if (to != null) { el.put("image", to[0]); changed = true; }
        }
        return changed;
    }

    private static boolean remapClip(Map<String, Object> c, Map<String, String[]> moved) {
        Map<String, Object> pics = U.map(c.get("images"));
        if (pics.isEmpty()) return false;
        boolean changed = false;
        Map<String, Object> vars = new LinkedHashMap<>(U.map(pics.get("variants")));
        String[] pl = moved.get(U.str(pics, "place"));
        if (pl != null) { pics.put("place", pl[0]); vars.put("place", U.obj("use", pl[1])); changed = true; }
        for (String k : List.of("characters", "things")) {
            List<Object> l = new ArrayList<>(U.list(pics.get(k)));
            for (int i = 0; i < l.size(); i++) {
                String[] to = moved.get(String.valueOf(l.get(i)));
                if (to == null) continue;
                l.set(i, to[0]);
                vars.put(k + "." + i, U.obj("use", to[1]));
                changed = true;
            }
            if (changed) pics.put(k, l);
        }
        if (!changed) return false;
        pics.put("variants", vars);
        c.put("images", pics);
        return true;
    }
}
