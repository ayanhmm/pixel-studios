package pixelstudios.imports;

import pixelstudios.ai.Generate;
import pixelstudios.catalog.Story;
import pixelstudios.catalog.Variants;
import pixelstudios.store.Store;
import pixelstudios.util.U;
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
        if (imp.doc.get("images") != null && !(imp.doc.get("images") instanceof List)) { imp.note("images", "images", "images must be a list of {name, kind, notes, picture}: left out."); return; }
        int i = 0;
        for (Object o : U.list(imp.doc.get("images"))) {
            String where = "images[" + i + "]";
            i++;
            Map<String, Object> x = o instanceof String s ? U.obj("name", s) : o instanceof Map<?, ?> m ? U.map(m) : null;
            if (x == null) { imp.note(where, where, "An image must be {name, kind, notes, picture} (or just a name): left out."); continue; }
            String name = imageName(imp, x, where);
            if (name == null) continue;
            String kind = imageKind(imp, x, where, name);
            String notes = U.str(x, "notes");
            if (notes.length() > 1000) { imp.note(where + ".notes", name, "Its notes are over 1,000 characters: cut to 1,000."); notes = U.head(notes, 1000); }
            String pic = null;
            if (U.truthy(x, "picture")) pic = ImportFileSteps.picture(imp, String.valueOf(x.get("picture")), where + ".picture", name);
            if (pic != null && pic.equals("skip-item")) continue;
            Map<String, Object> existing = null;
            for (Map<String, Object> y : U.maps(imp.reel.get("images"))) if (U.str(y, "name").equalsIgnoreCase(name)) existing = y;
            if (existing == null && U.list(imp.reel.get("images")).size() + added >= Story.MAX) { imp.note(where, name, "A video has at most " + Story.MAX + " images: left out."); continue; }
            if (existing != null) updated++; else added++;
            String var = cardVariant(imp, x, where, name, pic);   // (2026-12-03) the card's own variant, by name
            if (!imp.apply) checkImage(imp, x, where, name, kind, pic, existing);
            else saveImage(imp, x, where, name, kind, notes, pic, existing, var);
        }
        imp.summary.put("images_added", (long) added);
        imp.summary.put("images_updated", (long) updated);
    }

    /** A card's variant (2026-12-03): one of its picture's, by name or id; "" for none (or its default). */
    static String cardVariant(ImportRun.Run imp, Map<String, Object> x, String where, String name, String pic) {
        if (!U.truthy(x, "variant")) return "";
        Map<String, Object> img = pic == null ? null : Store.IMAGES.get(pic);
        if (img == null) { imp.note(where + ".variant", name, "A variant is picked from its picture's variants, and it has no picture from your images: left out."); return ""; }
        String v = variantOf(imp, img, String.valueOf(x.get("variant")), where + ".variant", name);
        return v == null || v.equals(U.str(img, "variant_id")) ? "" : v;
    }

    /** A variant of img by name or id, or the owner's choice (another of its variants, or null: its default). */
    static String variantOf(ImportRun.Run imp, Map<String, Object> img, String want, String id, String where) {
        Map<String, Object> f = Variants.find(img, want);
        if (f != null) return U.str(f, "id");
        List<String> opts = new ArrayList<>(List.of("default", "Show its default (“" + Variants.defaultName(img) + "”)"));
        for (Map<String, Object> v : Variants.list(img)) { opts.add("use:" + U.str(v, "id")); opts.add("Use “" + U.str(v, "name") + "”"); }
        String chosen = imp.issue(id, where, "“" + U.str(img, "name") + "” has no variant “" + want + "”" + (Variants.list(img).isEmpty() ? " (it has none yet: Catalog → Images → ✎ → Variants)" : "") + ".", "default", opts.toArray(new String[0]));
        return chosen.startsWith("use:") ? chosen.substring(4) : null;
    }

    /** The Catalog image behind a picture a scene names: one of your images, a card's, or one this import gives a card. */
    static Map<String, Object> imageFor(ImportRun.Run imp, String pid) {
        if (pid == null) return null;
        if (Store.IMAGES.containsKey(pid)) return Store.IMAGES.get(pid);
        Map<String, Object> card = Story.item(imp.reel, pid);
        if (imp.newPics.containsKey(pid)) return Store.IMAGES.get(imp.newPics.get(pid));
        return card == null ? null : Store.IMAGES.get(U.str(card, "library"));
    }

    /** A scene's variants (2026-12-03): {key: "Name" | {use?, switch?: [{to, when, offset?}]}}, names made ids. */
    static void sceneVariants(ImportRun.Run imp, Map<String, Object> m, Map<String, Object> out, String where, String label) {
        if (m.get("variants") == null) return;
        if (!(m.get("variants") instanceof Map)) { imp.note(where + ".images.variants", label + " → variants", "variants is {place | characters.<n> | things.<n>: a variant's name, or {use, switch}}: left out."); return; }
        Map<String, Object> res = new LinkedHashMap<>();
        for (var e : U.map(m.get("variants")).entrySet()) {
            String key = e.getKey(), w = where + ".images.variants." + key, l = label + " → variants → " + key;
            if (!Variants.KEY.matcher(key).matches()) { imp.note(w, l, "Not a picture of the scene (place, characters.<n>, things.<n>, or all): left out."); continue; }
            if (key.equals("all")) {   // (2026-12-03) the whole scene, by name: kept as names
                Map<String, Object> o = e.getValue() instanceof Map<?, ?> mm ? new LinkedHashMap<>(U.map(mm)) : U.obj();
                String bad = Variants.sceneError(U.obj("variants", U.obj("all", o)), null);
                if (bad != null) { imp.note(w, l, "Variants: " + bad + ": left out."); continue; }
                if (!o.isEmpty()) res.put("all", o);
                continue;
            }
            Map<String, Object> img = imageFor(imp, Variants.slotPic(out, key));
            if (img == null) { imp.note(w, l, "The scene has no picture from your images there, so it has no variants: left out."); continue; }
            Map<String, Object> s = e.getValue() instanceof String str ? U.obj("use", str) : U.map(e.getValue()), o = new LinkedHashMap<>();
            if (U.truthy(s, "use")) { String v = variantOf(imp, img, U.str(s, "use"), w + ".use", l); if (v != null) o.put("use", v); }
            List<Object> sw = new ArrayList<>();
            int k = 0;
            for (Map<String, Object> x : U.maps(s.get("switch"))) {
                String v = variantOf(imp, img, U.str(x, "to"), w + ".switch[" + k + "]", l + " → switch");
                k++;
                if (v == null) v = Variants.defaultId(img);
                Map<String, Object> y = new LinkedHashMap<>(x);
                y.put("to", v);
                sw.add(y);
            }
            if (!sw.isEmpty()) o.put("switch", sw);
            String bad = Variants.sceneError(U.obj("variants", U.obj(key, o)), null);
            if (bad != null) { imp.note(w, l, "Variants: " + bad + ": left out."); continue; }
            if (!o.isEmpty()) res.put(key, o);
        }
        if (!res.isEmpty()) out.put("variants", res);
    }

    /** (2026-12-03) flip is replaced by faces: an old document's flips are taken out, each with a note. */
    static void dropFlips(ImportRun.Run imp, Object cast, String where, String label) {
        if (!(cast instanceof Map)) return;
        Map<String, Object> c = U.map(cast);
        int k = 0;
        for (Map<String, Object> x : U.maps(c.get("characters"))) { if (x.remove("flip") != null) imp.note(where + ".cast.characters[" + k + "].flip", label + " → character " + (k + 1), "flip is no longer used: say which way it looks with faces (left, right or as drawn). Left out."); k++; }
        k = 0;
        for (Map<String, Object> x : U.maps(U.map(c.get("things")).get("items"))) { if (x.remove("flip") != null) imp.note(where + ".cast.things[" + k + "].flip", label + " → thing " + (k + 1), "flip is no longer used: say faces (left, right or as drawn). Left out."); k++; }
    }

    /** An image's name (cut to 60 characters), or null (with a note) when it has none. */
    static String imageName(ImportRun.Run imp, Map<String, Object> x, String where) {
        String name = U.str(x, "name").strip();
        if (name.isEmpty()) { imp.note(where, where, "An image needs a name: left out."); return null; }
        if (name.length() > 60) { imp.note(where + ".name", where + " → " + name, "Names are at most 60 characters: cut to 60."); name = U.head(name, 60); }
        return name;
    }

    /** An image's kind: character, place or thing (none given: a character; one that isn't: a thing). */
    static String imageKind(ImportRun.Run imp, Map<String, Object> x, String where, String name) {
        String kind = U.str(x, "kind").toLowerCase(Locale.ROOT);
        if (!Story.KINDS.contains(kind)) {
            if (!kind.isEmpty()) imp.note(where + ".kind", name, "Its kind “" + kind + "” isn't character, place or thing: it's a thing (change it in its card).");
            kind = kind.isEmpty() ? "character" : "thing";
        }
        return kind;
    }

    /** While checking: the image as it will be (scenes may name it), and its Generate settings checked. */
    static void checkImage(ImportRun.Run imp, Map<String, Object> x, String where, String name, String kind, String pic, Map<String, Object> existing) {
        imp.itemIds.putIfAbsent(name.toLowerCase(Locale.ROOT), existing != null ? U.str(existing, "id") : "new:" + name);
        if (pic != null && !pic.equals("none")) { imp.linked.add(pic); imp.newPics.put(existing != null ? U.str(existing, "id") : "new:" + name, pic); }
        String bad = x.get("gen") == null ? null : Generate.specError(x.get("gen"), "image", kind);
        if (bad != null) imp.note(where + ".gen", name, bad + ": kept without it.");
    }

    /** Importing: the image added (or changed), then given its picture. */
    static void saveImage(ImportRun.Run imp, Map<String, Object> x, String where, String name, String kind, String notes, String pic, Map<String, Object> existing, String var) {
        Map<String, Object> body = U.obj("kind", kind, "name", name, "notes", notes);
        if (existing != null) body.put("id", U.str(existing, "id"));
        if (x.containsKey("gen")) {   // got from a prompt at Compile (Generate)
            String bad = x.get("gen") == null ? null : Generate.specError(x.get("gen"), "image", kind);
            if (bad != null) imp.note(where + ".gen", name, bad + ": kept without it.");
            else body.put("gen", x.get("gen"));
        }
        Map<String, Object> got = ImportRun.Run.answer(imp.call("POST", body, "reels", imp.rid, "images"));
        if (got == null) return;
        String sid = U.str(got, "id");
        imp.itemIds.put(name.toLowerCase(Locale.ROOT), sid);
        if (pic != null && !pic.equals("none") && (existing == null || !pic.equals(U.str(existing, "library")) || !var.equals(U.str(existing, "variant")))) {
            imp.call("POST", var.isEmpty() ? U.obj("from_image", pic) : U.obj("from_image", pic, "variant", var), "reels", imp.rid, "images", sid, "image");
            imp.linked.add(pic);
        }
    }
}
