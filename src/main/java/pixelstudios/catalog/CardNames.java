package pixelstudios.catalog;

import pixelstudios.store.Records;
import pixelstudios.store.Store;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Cards by name (2026-12-15): a scene's Images name a card by its id, but a name is an easy slip. A name that is exactly one
 * of the video's cards (or, when the video has none, one of its project's) is read as that card's id; a name that several
 * cards share is refused with their ids; a wrong id's error says which id to use.
 */
public final class CardNames {
    private CardNames() {}

    /** The video's own cards called this (ignoring case), else the project's ones. */
    public static List<Map<String, Object>> named(Map<String, Object> reel, String name) {
        String want = name == null ? "" : name.strip().toLowerCase(Locale.ROOT);
        List<Map<String, Object>> own = new ArrayList<>(), common = new ArrayList<>();
        if (reel == null || want.isEmpty()) return own;
        for (Map<String, Object> c : Util.maps(reel.get(Keys.IMAGES))) if (Util.str(c, Keys.NAME).strip().toLowerCase(Locale.ROOT).equals(want)) own.add(c);
        Map<String, Object> project = Records.project(reel);
        if (project != null) for (Map<String, Object> c : Util.maps(project.get(Keys.IMAGES))) if (Util.str(c, Keys.NAME).strip().toLowerCase(Locale.ROOT).equals(want)) common.add(c);
        return own.isEmpty() ? common : own;
    }

    /** What to add to "isn't one of this video's images": the card id to use instead, or "". */
    public static String useHint(Map<String, Object> reel, String id) {
        List<Map<String, Object>> hit = named(reel, id);
        Map<String, Object> img;
        synchronized (Store.LOCK) { img = Store.IMAGES.get(id); }
        if (hit.isEmpty() && img != null) hit = named(reel, Util.str(img, Keys.NAME));
        if (hit.isEmpty()) return "";
        List<String> ids = new ArrayList<>();
        for (Map<String, Object> c : hit) ids.add(Util.str(c, Keys.ID));
        return hit.size() == 1 ? " Use " + ids.get(0) + " (the video's card “" + Util.str(hit.get(0), Keys.NAME) + "”): scenes name cards by id."
                : " Several cards have that name (" + String.join(", ", ids) + "): use one of those ids.";
    }

    /** Turns the card names in a scene's images (place, characters, things) into card ids, in place; the error when a name
     *  is shared by several cards, else null. Ids, Catalog ids and unknown names are left for the usual check. */
    public static String mapNames(Map<String, Object> reel, Object images) {
        if (reel == null || !(images instanceof Map<?, ?>)) return null;
        Map<String, Object> m = Util.map(images);
        if (m.get(Keys.PLACE) instanceof String p && !p.isEmpty()) {
            String r = mapOne(reel, p);
            if (r != null && r.startsWith("!")) return r.substring(1);
            if (r != null) m.put(Keys.PLACE, r);
        }
        for (String k : List.of("characters", "things")) {
            if (!(m.get(k) instanceof List<?> l)) continue;
            List<Object> out = new ArrayList<>();
            for (Object o : l) {
                String r = o instanceof String s ? mapOne(reel, s) : null;
                if (r != null && r.startsWith("!")) return r.substring(1);
                out.add(r != null ? r : o);
            }
            m.put(k, out);
        }
        return null;
    }

    /** The card id for a name; "!message" for a shared name; null to leave it. */
    private static String mapOne(Map<String, Object> reel, String s) {
        if (Cards.ownPicture(reel, s)) return null;
        List<Map<String, Object>> hit = named(reel, s);
        if (hit.size() == 1) return Util.str(hit.get(0), Keys.ID);
        if (hit.size() > 1) {
            List<String> ids = new ArrayList<>();
            for (Map<String, Object> c : hit) ids.add(Util.str(c, Keys.ID));
            return "!Images: '" + s + "' is the name of several cards (" + String.join(", ", ids) + "): use one of those ids.";
        }
        return null;
    }
}
