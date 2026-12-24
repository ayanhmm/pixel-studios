package pixelstudios.imports;

import pixelstudios.imports.api.ImportKeys;
import pixelstudios.util.Keys;
import pixelstudios.ai.Generate;
import pixelstudios.catalog.Story;
import pixelstudios.catalog.Variants;
import pixelstudios.store.Store;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** One import: the document's pictures and their variants. */
final class ImportPictureSteps {
    // ---- the video's images: added or changed by name, with their pictures from your images

    static void images(ImportRun.Run imp) {
        int added = 0, updated = 0;
        if (imp.doc.get(Keys.IMAGES) != null && !(imp.doc.get(Keys.IMAGES) instanceof List)) { imp.note("images", "images", "images must be a list of {name, kind, notes, picture}: left out."); return; }
        int i = 0;
        for (Object o : Util.list(imp.doc.get(Keys.IMAGES))) {
            String where = "images[" + i + "]";
            i++;
            Map<String, Object> x = o instanceof String s ? Util.obj(Keys.NAME, s) : o instanceof Map<?, ?> m ? Util.map(m) : null;
            if (x == null) { imp.note(where, where, "An image must be {name, kind, notes, picture} (or just a name): left out."); continue; }
            String name = imageName(imp, x, where);
            if (name == null) continue;
            String kind = imageKind(imp, x, where, name);
            String notes = Util.str(x, Keys.NOTES);
            if (notes.length() > 1000) { imp.note(where + ".notes", name, "Its notes are over 1,000 characters: cut to 1,000."); notes = Util.head(notes, 1000); }
            String pic = null;
            if (Util.truthy(x, Keys.PICTURE)) pic = ImportFileSteps.picture(imp, String.valueOf(x.get(Keys.PICTURE)), where + ".picture", name);
            if (pic != null && pic.equals("skip-item")) continue;
            Map<String, Object> existing = null;
            for (Map<String, Object> y : Util.maps(imp.reel.get(Keys.IMAGES))) if (Util.str(y, Keys.NAME).equalsIgnoreCase(name)) existing = y;
            if (existing == null && Util.list(imp.reel.get(Keys.IMAGES)).size() + added >= Story.MAX) { imp.note(where, name, "A video has at most " + Story.MAX + " images: left out."); continue; }
            if (existing != null) updated++; else added++;
            String var = cardVariant(imp, x, where, name, pic);   // (2026-12-03) the card's own variant, by name
            if (!imp.apply) checkImage(imp, x, where, name, kind, pic, existing);
            else saveImage(imp, x, where, name, kind, notes, pic, existing, var);
        }
        imp.summary.put(ImportKeys.IMAGES_ADDED, (long) added);
        imp.summary.put(ImportKeys.IMAGES_UPDATED, (long) updated);
    }

    /** A card's variant (2026-12-03): one of its picture's, by name or id; "" for none (or its default). */
    static String cardVariant(ImportRun.Run imp, Map<String, Object> x, String where, String name, String pic) {
        if (!Util.truthy(x, Keys.VARIANT)) return "";
        Map<String, Object> img = pic == null ? null : Store.IMAGES.get(pic);
        if (img == null) { imp.note(where + ".variant", name, "A variant is picked from its picture's variants, and it has no picture from your images: left out."); return ""; }
        String v = variantOf(imp, img, String.valueOf(x.get(Keys.VARIANT)), where + ".variant", name);
        return v == null || v.equals(Util.str(img, Keys.VARIANT_ID)) ? "" : v;
    }

    /** A variant of img by name or id, or the owner's choice (another of its variants, or null: its default). */
    static String variantOf(ImportRun.Run imp, Map<String, Object> img, String want, String id, String where) {
        Map<String, Object> f = Variants.find(img, want);
        if (f != null) return Util.str(f, Keys.ID);
        List<String> opts = new ArrayList<>(List.of("default", "Show its default (“" + Variants.defaultName(img) + "”)"));
        for (Map<String, Object> v : Variants.list(img)) { opts.add("use:" + Util.str(v, Keys.ID)); opts.add("Use “" + Util.str(v, Keys.NAME) + "”"); }
        String chosen = imp.issue(id, where, "“" + Util.str(img, Keys.NAME) + "” has no variant “" + want + "”" + (Variants.list(img).isEmpty() ? " (it has none yet: Catalog → Images → ✎ → Variants)" : "") + ".", "default", opts.toArray(new String[0]));
        return chosen.startsWith("use:") ? chosen.substring(4) : null;
    }

    /** The Catalog image behind a picture a scene names: one of your images, a card's, or one this import gives a card. */
    static Map<String, Object> imageFor(ImportRun.Run imp, String pid) {
        if (pid == null) return null;
        if (Store.IMAGES.containsKey(pid)) return Store.IMAGES.get(pid);
        Map<String, Object> card = Story.item(imp.reel, pid);
        if (imp.newPics.containsKey(pid)) return Store.IMAGES.get(imp.newPics.get(pid));
        return card == null ? null : Store.IMAGES.get(Util.str(card, Keys.LIBRARY));
    }

    /** A scene's variants (2026-12-03): {key: "Name" | {use?, switch?: [{to, when, offset?}]}}, names made ids. */
    static void sceneVariants(ImportRun.Run imp, Map<String, Object> m, Map<String, Object> out, String where, String label) {
        if (m.get(Keys.VARIANTS) == null) return;
        if (!(m.get(Keys.VARIANTS) instanceof Map)) { imp.note(where + ".images.variants", label + " → variants", "variants is {place | characters.<n> | things.<n>: a variant's name, or {use, switch}}: left out."); return; }
        Map<String, Object> res = new LinkedHashMap<>();
        for (var e : Util.map(m.get(Keys.VARIANTS)).entrySet()) {
            String key = e.getKey(), w = where + ".images.variants." + key, l = label + " → variants → " + key;
            if (!Variants.KEY.matcher(key).matches()) { imp.note(w, l, "Not a picture of the scene (place, characters.<n>, things.<n>, or all): left out."); continue; }
            if (key.equals("all")) {   // (2026-12-03) the whole scene, by name: kept as names
                Map<String, Object> o = e.getValue() instanceof Map<?, ?> mm ? new LinkedHashMap<>(Util.map(mm)) : Util.obj();
                String bad = Variants.sceneError(Util.obj(Keys.VARIANTS, Util.obj(Keys.ALL, o)), null);
                if (bad != null) { imp.note(w, l, "Variants: " + bad + ": left out."); continue; }
                if (!o.isEmpty()) res.put(Keys.ALL, o);
                continue;
            }
            Map<String, Object> img = imageFor(imp, Variants.slotPic(out, key));
            if (img == null) { imp.note(w, l, "The scene has no picture from your images there, so it has no variants: left out."); continue; }
            Map<String, Object> s = e.getValue() instanceof String str ? Util.obj(Keys.USE, str) : Util.map(e.getValue()), o = new LinkedHashMap<>();
            if (Util.truthy(s, Keys.USE)) { String v = variantOf(imp, img, Util.str(s, Keys.USE), w + ".use", l); if (v != null) o.put(Keys.USE, v); }
            List<Object> sw = new ArrayList<>();
            int k = 0;
            for (Map<String, Object> x : Util.maps(s.get(Keys.SWITCH))) {
                String v = variantOf(imp, img, Util.str(x, Keys.TO), w + ".switch[" + k + "]", l + " → switch");
                k++;
                if (v == null) v = Variants.defaultId(img);
                Map<String, Object> y = new LinkedHashMap<>(x);
                y.put(Keys.TO, v);
                sw.add(y);
            }
            if (!sw.isEmpty()) o.put(Keys.SWITCH, sw);
            String bad = Variants.sceneError(Util.obj(Keys.VARIANTS, Util.obj(key, o)), null);
            if (bad != null) { imp.note(w, l, "Variants: " + bad + ": left out."); continue; }
            if (!o.isEmpty()) res.put(key, o);
        }
        if (!res.isEmpty()) out.put(Keys.VARIANTS, res);
    }

    /** (2026-12-03) flip is replaced by faces: an old document's flips are taken out, each with a note. */
    static void dropFlips(ImportRun.Run imp, Object cast, String where, String label) {
        if (!(cast instanceof Map)) return;
        Map<String, Object> c = Util.map(cast);
        int k = 0;
        for (Map<String, Object> x : Util.maps(c.get(Keys.CHARACTERS))) { if (x.remove(Keys.FLIP) != null) imp.note(where + ".cast.characters[" + k + "].flip", label + " → character " + (k + 1), "flip is no longer used: say which way it looks with faces (left, right or as drawn). Left out."); k++; }
        k = 0;
        for (Map<String, Object> x : Util.maps(Util.map(c.get(Keys.THINGS)).get(Keys.ITEMS))) { if (x.remove(Keys.FLIP) != null) imp.note(where + ".cast.things[" + k + "].flip", label + " → thing " + (k + 1), "flip is no longer used: say faces (left, right or as drawn). Left out."); k++; }
    }

    /** An image's name (cut to 60 characters), or null (with a note) when it has none. */
    static String imageName(ImportRun.Run imp, Map<String, Object> x, String where) {
        String name = Util.str(x, Keys.NAME).strip();
        if (name.isEmpty()) { imp.note(where, where, "An image needs a name: left out."); return null; }
        if (name.length() > 60) { imp.note(where + ".name", where + " → " + name, "Names are at most 60 characters: cut to 60."); name = Util.head(name, 60); }
        return name;
    }

    /** An image's kind: character, place or thing (none given: a character; one that isn't: a thing). */
    static String imageKind(ImportRun.Run imp, Map<String, Object> x, String where, String name) {
        String kind = Util.str(x, Keys.KIND).toLowerCase(Locale.ROOT);
        if (!Story.KINDS.contains(kind)) {
            if (!kind.isEmpty()) imp.note(where + ".kind", name, "Its kind “" + kind + "” isn't character, place or thing: it's a thing (change it in its card).");
            kind = kind.isEmpty() ? "character" : "thing";
        }
        return kind;
    }

    /** While checking: the image as it will be (scenes may name it), and its Generate settings checked. */
    static void checkImage(ImportRun.Run imp, Map<String, Object> x, String where, String name, String kind, String pic, Map<String, Object> existing) {
        // (2026-12-24) put, as when it is imported: the document's own picture wins over the project's of the same name
        imp.itemIds.put(name.toLowerCase(Locale.ROOT), existing != null ? Util.str(existing, Keys.ID) : "new:" + name);
        if (pic != null && !pic.equals("none")) { imp.linked.add(pic); imp.newPics.put(existing != null ? Util.str(existing, Keys.ID) : "new:" + name, pic); }
        String bad = x.get(Keys.GEN) == null ? null : Generate.specError(x.get(Keys.GEN), "image", kind);
        if (bad != null) imp.note(where + ".gen", name, bad + ": kept without it.");
    }

    /** Importing: the image added (or changed), then given its picture. */
    static void saveImage(ImportRun.Run imp, Map<String, Object> x, String where, String name, String kind, String notes, String pic, Map<String, Object> existing, String var) {
        Map<String, Object> body = Util.obj(Keys.KIND, kind, Keys.NAME, name, Keys.NOTES, notes);
        if (existing != null) body.put(Keys.ID, Util.str(existing, Keys.ID));
        if (x.containsKey(Keys.GEN)) {   // got from a prompt at Compile (Generate)
            String bad = x.get(Keys.GEN) == null ? null : Generate.specError(x.get(Keys.GEN), "image", kind);
            if (bad != null) imp.note(where + ".gen", name, bad + ": kept without it.");
            else body.put(Keys.GEN, x.get(Keys.GEN));
        }
        Map<String, Object> got = ImportRun.Run.answer(imp.call("POST", body, "reels", imp.rid, "images"));
        if (got == null) return;
        String sid = Util.str(got, Keys.ID);
        imp.itemIds.put(name.toLowerCase(Locale.ROOT), sid);
        if (pic != null && !pic.equals("none") && (existing == null || !pic.equals(Util.str(existing, Keys.LIBRARY)) || !var.equals(Util.str(existing, Keys.VARIANT)))) {
            imp.call("POST", var.isEmpty() ? Util.obj(Keys.FROM_IMAGE, pic) : Util.obj(Keys.FROM_IMAGE, pic, Keys.VARIANT, var), "reels", imp.rid, "images", sid, "image");
            imp.linked.add(pic);
        }
    }
}
