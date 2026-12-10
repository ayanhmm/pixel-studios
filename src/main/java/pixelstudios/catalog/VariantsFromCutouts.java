package pixelstudios.catalog;

import pixelstudios.util.U;
import pixelstudios.store.StoreSaves;
import pixelstudios.store.Store;
import java.util.Map;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.ArrayList;

/** Once, at start: older cut-outs become variants, and what named them follows. */
public final class VariantsFromCutouts {
    private VariantsFromCutouts() {}

    /** Cut-outs were hidden pictures of their own ({parent}); since 2026-12-03 they're a variant of their picture ("No
     *  background"). Each is moved once at start: its picture gets the variant (was: its old id), cards that used it
     *  use the picture with that variant, scenes that named it name the picture and pick that variant, and its record
     *  goes (its file is the variant's now). True when anything moved. Under the lock. */
    public static boolean fromCutouts() {
        Map<String, String[]> moved = new LinkedHashMap<>();   // old id -> {picture id, variant id}
        for (Map<String, Object> x : new ArrayList<>(Store.IMAGES.values())) {
            Map<String, Object> parent = Store.IMAGES.get(U.str(x, "parent"));
            if (!U.truthy(x, "parent") || parent == null || U.truthy(parent, "parent")) continue;
            Map<String, Object> v = U.obj("id", U.newId("v"), "name", Variants.freeName(parent, Variants.NO_BG), "file", U.str(x, "file"), "source", U.str(x, "source"),
                    "created", U.truthy(x, "created") ? U.str(x, "created") : U.stamp(), "transparent", true, "was", U.str(x, "id"));
            if (U.truthy(x, "cutout_by")) v.put("cutout_by", U.str(x, "cutout_by"));
            Variants.defaultId(parent);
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
