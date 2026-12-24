package pixelstudios.catalog;

import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.StoreSaves;
import pixelstudios.store.TemplateData;
import pixelstudios.templates.Templates;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** (2026-12-24, owner) Deleting a picture or sound that is in use: takes its id off everything that names it, so a scene, card,
 *  template or movement that showed it simply shows none (the same places {@link MediaStore#usesOf} lists), and saves each one. */
public final class Unlink {
    private Unlink() {}

    /** Takes id off every template, block, project, video (and its scenes), other picture's movements and movement. Returns the places changed. */
    public static int everywhere(String id, String skipImage) {
        int[] n = {0};
        synchronized (Store.LOCK) {
            for (Map<String, Object> t : TemplateData.MY_TEMPLATES.values()) if (clean(t, id, n)) StoreFiles.writeJson(Templates.templatePath(Util.str(t, Keys.ID)), t);
            for (Map<String, Object> b : TemplateData.MY_BLOCKS.values()) if (clean(b, id, n)) StoreFiles.writeJson(Templates.blockPath(Util.str(b, Keys.KIND), Util.str(b, Keys.ID)), b);
            for (Map<String, Object> p : Store.PROJECTS.values()) if (clean(p, id, n)) StoreSaves.saveProject(p);
            for (Map<String, Object> r : Store.REELS.values()) {
                boolean top = false;
                Object clips = r.remove(Keys.CLIPS);
                try { top = clean(r, id, n); } finally { if (clips != null) r.put(Keys.CLIPS, clips); }
                boolean any = top;
                for (Map<String, Object> c : Util.maps(clips)) if (clean(c, id, n)) { StoreSaves.saveClip(r, c); any = true; }
                if (top) StoreSaves.saveReel(r);
                if (any) StoreChanges.touchReel(r);
            }
            for (Map<String, Object> im : new ArrayList<>(Store.IMAGES.values()))
                if (!Util.str(im, Keys.ID).equals(skipImage) && !Util.str(im, Keys.ID).equals(id) && im.get(Keys.MOVES) != null) {
                    Object was = im.get(Keys.MOVES); int before = n[0];
                    Object now = strip(was, id, n);
                    if (n[0] != before) { im.put(Keys.MOVES, now); Variants.save(im); }
                    else for (Map<String, Object> v : Variants.list(im)) { int b2 = n[0]; Object vm = strip(v.get(Keys.MOVES), id, n); if (n[0] != b2) { v.put(Keys.MOVES, vm); Variants.save(im); } }
                }
            for (Map<String, Object> m : Movements.MINE.values()) if (clean(m, id, n)) StoreFiles.writeJson(Movements.dir().resolve(Util.str(m, Keys.ID) + ".json"), m);
        }
        return n[0];
    }

    /** Removes id from this map (its own "id" is never touched) and below; true when something was taken off. */
    private static boolean clean(Map<String, Object> m, String id, int[] n) {
        int before = n[0];
        for (String k : new ArrayList<>(m.keySet())) {
            if (k.equals(Keys.ID)) continue;
            Object v = m.get(k);
            if (id.equals(v)) { m.remove(k); n[0]++; }
            else { Object now = strip(v, id, n); if (now != v) m.put(k, now); }
        }
        return n[0] != before;
    }

    /** A copy of o without id (map values equal to it dropped, list entries removed), or o itself when it did not name it. */
    private static Object strip(Object o, String id, int[] n) {
        if (o instanceof Map<?, ?> m) {
            int before = n[0];
            Map<String, Object> out = new LinkedHashMap<>();
            for (Map.Entry<?, ?> e : m.entrySet()) {
                if (String.valueOf(e.getKey()).equals(Keys.ID)) { out.put(Keys.ID, e.getValue()); continue; }
                if (id.equals(e.getValue())) { n[0]++; continue; }
                out.put(String.valueOf(e.getKey()), strip(e.getValue(), id, n));
            }
            return n[0] == before ? o : out;
        }
        if (o instanceof List<?> l) {
            int before = n[0];
            List<Object> out = new ArrayList<>();
            for (Object v : l) { if (id.equals(v)) { n[0]++; continue; } out.add(strip(v, id, n)); }
            return n[0] == before ? o : out;
        }
        return o;
    }
}
