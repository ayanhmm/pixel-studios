package pixelstudios.catalog;

import pixelstudios.util.Log;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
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
            Map<String, Object> parent = Store.IMAGES.get(Util.str(x, Keys.PARENT));
            if (!Util.truthy(x, Keys.PARENT) || parent == null || Util.truthy(parent, Keys.PARENT)) continue;
            Map<String, Object> v = Util.obj(Keys.ID, Util.newId("v"), Keys.NAME, Variants.freeName(parent, Variants.NO_BG), Keys.FILE, Util.str(x, Keys.FILE), Keys.SOURCE, Util.str(x, Keys.SOURCE),
                    Keys.CREATED, Util.truthy(x, Keys.CREATED) ? Util.str(x, Keys.CREATED) : Util.stamp(), Keys.TRANSPARENT, true, Keys.WAS, Util.str(x, Keys.ID));
            if (Util.truthy(x, Keys.CUTOUT_BY)) v.put(Keys.CUTOUT_BY, Util.str(x, Keys.CUTOUT_BY));
            Variants.defaultId(parent);
            List<Object> vs = new ArrayList<>(Util.list(parent.get(Keys.VARIANTS)));
            vs.add(v);
            parent.put(Keys.VARIANTS, vs);
            MediaStore.saveImage(parent);
            Store.removeImage(Util.str(x, Keys.ID));
            Util.deleteQuietly(Library.imageDir().resolve(Util.str(x, Keys.ID) + ".json"));
            pixelstudios.store.ChangedItems.noteItem("images", Util.str(x, Keys.ID));   // deleted around StoreFiles
            moved.put(Util.str(x, Keys.ID), new String[]{Util.str(parent, Keys.ID), Util.str(v, Keys.ID)});
        }
        if (moved.isEmpty()) return false;
        for (Map<String, Object> o : new ArrayList<>(Store.PROJECTS.values())) if (remapCards(o, moved)) StoreSaves.saveProject(o);
        for (Map<String, Object> r : new ArrayList<>(Store.REELS.values())) {
            boolean changed = remapCards(r, moved);
            for (Map<String, Object> c : Util.maps(r.get(Keys.CLIPS))) if (remapClip(c, moved)) StoreSaves.saveClip(r, c);
            if (changed) StoreSaves.saveReel(r);
        }
        MediaStore.writeIndex();
        Log.info("Variants: " + moved.size() + " picture(s) without their background became a variant of their picture.");
        return true;
    }
    private static boolean remapCards(Map<String, Object> owner, Map<String, String[]> moved) {
        boolean changed = false;
        for (Map<String, Object> card : Util.maps(owner.get(Keys.IMAGES))) {
            String[] to = moved.get(Util.str(card, Keys.LIBRARY));
            if (to == null) continue;
            card.put(Keys.LIBRARY, to[0]);
            card.put(Keys.VARIANT, to[1]);
            changed = true;
        }
        for (Map<String, Object> el : Util.maps(owner.get(Keys.ELEMENTS))) {
            String[] to = moved.get(Util.str(el, Keys.IMAGE));
            if (to != null) { el.put(Keys.IMAGE, to[0]); changed = true; }
        }
        return changed;
    }
    private static boolean remapClip(Map<String, Object> c, Map<String, String[]> moved) {
        Map<String, Object> pics = Util.map(c.get(Keys.IMAGES));
        if (pics.isEmpty()) return false;
        boolean changed = false;
        Map<String, Object> vars = new LinkedHashMap<>(Util.map(pics.get(Keys.VARIANTS)));
        String[] pl = moved.get(Util.str(pics, Keys.PLACE));
        if (pl != null) { pics.put(Keys.PLACE, pl[0]); vars.put(Keys.PLACE, Util.obj(Keys.USE, pl[1])); changed = true; }
        for (String k : List.of("characters", "things")) {
            List<Object> l = new ArrayList<>(Util.list(pics.get(k)));
            for (int i = 0; i < l.size(); i++) {
                String[] to = moved.get(String.valueOf(l.get(i)));
                if (to == null) continue;
                l.set(i, to[0]);
                vars.put(k + "." + i, Util.obj(Keys.USE, to[1]));
                changed = true;
            }
            if (changed) pics.put(k, l);
        }
        if (!changed) return false;
        pics.put(Keys.VARIANTS, vars);
        c.put(Keys.IMAGES, pics);
        return true;
    }
}
