package pixelstudios.catalog;

import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.config.Config;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * (2026-12-29, the owner: "in that alerts tab user should also have option to enable/disable alerts or add alerts of his own", for
 * pictures, sounds, videos and a video in the clips editor) What the owner decided about an item's alerts, kept on the item itself as
 * {@code alerts: {all_off?: true, off?: [key…], own?: [{id, text, off?, scene_id?}]}}. What the studio finds by itself is worked out each
 * time and never saved; a key names one kind of it: the kind for a Catalog item, "scene id|kind" for a video (its texts carry numbers that
 * change, so a kind in a scene is what is turned off). An item without the field has every alert on.
 */
public final class Alerts {
    private Alerts() {}

    public static final String OWN_KIND = "Your alert", OFF = "off", ON = "on", FIELD = CatalogKeys.ALERTS;
    static final int MAX_OWN = pixelstudios.config.Limits.value("own-alerts"), MAX_TEXT = 300, MAX_OFF = 300, MAX_KEY = 160;

    /** What is on (found and the owner's own) and what was found but is turned off. */
    public record Split(List<Map<String, Object>> on, List<Map<String, Object>> off) {}

    /** Why this can't be kept, or null. */
    public static String error(Object v) {
        if (v == null) return null;
        if (!(v instanceof Map<?, ?>)) return "alerts is {all_off, off, own}, or null for every alert on.";
        Map<String, Object> m = Util.map(v);
        for (String k : m.keySet()) if (!List.of("all_off", OFF, ON, "own").contains(k)) return "alerts has all_off, off, on and own, not " + k + ".";
        for (String list : List.of(OFF, ON)) {
            if (Util.list(m.get(list)).size() > MAX_OFF) return "At most " + MAX_OFF + " alerts can be turned " + list + ".";
            for (Object o : Util.list(m.get(list))) if (!(o instanceof String s) || s.isBlank() || s.length() > MAX_KEY) return "alerts." + list + " is a list of alert names.";
        }
        if (Util.list(m.get("own")).size() > MAX_OWN) return "At most " + MAX_OWN + " alerts of your own.";
        for (Object o : Util.list(m.get("own"))) {
            String t = Util.str(Util.map(o), Keys.TEXT).strip();
            if (t.isEmpty() || t.length() > MAX_TEXT) return "An alert of your own needs words, at most " + MAX_TEXT + " characters.";
            if (Util.str(Util.map(o), "scene_id").length() > 80 || Util.str(Util.map(o), Keys.ID).length() > 40) return "An alert's id or scene is too long.";
        }
        return null;
    }

    /** Keeps what was sent on the item (checked with error first); nothing left to say takes the field off. */
    public static void apply(Map<String, Object> item, Map<String, Object> body) {
        if (!body.containsKey(FIELD)) return;
        Map<String, Object> m = Util.map(body.get(FIELD)), out = new java.util.LinkedHashMap<>();
        if (Util.truthy(m, "all_off")) out.put("all_off", true);
        Set<Object> off = new LinkedHashSet<>(Util.list(m.get(OFF)));
        if (!off.isEmpty()) out.put(OFF, new ArrayList<>(off));
        Set<Object> on = new LinkedHashSet<>(Util.list(m.get(ON)));   // (2027-01-01) alerts that start off (on: false in the list) that the owner turned on
        if (!on.isEmpty()) out.put(ON, new ArrayList<>(on));
        List<Object> own = new ArrayList<>();
        Set<String> ids = new LinkedHashSet<>();
        for (Map<String, Object> o : Util.maps(m.get("own"))) {
            String id = Util.str(o, Keys.ID);
            for (int n = own.size() + 1; id.isBlank() || !ids.add(id); n++) id = "a-" + n;
            Map<String, Object> a = Util.obj(Keys.ID, id, Keys.TEXT, Util.str(o, Keys.TEXT).strip());
            if (Util.truthy(o, OFF)) a.put(OFF, true);
            if (Util.truthy(o, "scene_id")) a.put("scene_id", Util.str(o, "scene_id"));
            own.add(a);
        }
        if (!own.isEmpty()) out.put("own", own);
        if (out.isEmpty()) item.remove(FIELD); else item.put(FIELD, out);
    }

    /** The item's alerts: what the studio found, sorted into on and off, and the owner's own that are on. */
    public static Split split(Map<String, Object> item, List<Map<String, Object>> found, Function<Map<String, Object>, String> key) {
        Map<String, Object> a = Util.map(item.get(FIELD));
        boolean all = Util.truthy(a, "all_off");
        List<Object> off = Util.list(a.get(OFF)), turnedOn = Util.list(a.get(ON));
        List<Map<String, Object>> on = new ArrayList<>(), not = new ArrayList<>();
        for (Map<String, Object> w : found) {
            // (2027-01-01) an alert of the list that starts off (WarningList "on": false) is off until its key is in alerts.on
            boolean startsOff = w.get("alert") instanceof String id && !WarningList.on(id) && !turnedOn.contains(key.apply(w));
            (all || startsOff || off.contains(key.apply(w)) ? not : on).add(w);
        }
        if (!all) for (Map<String, Object> o : Util.maps(a.get("own"))) if (!Util.truthy(o, OFF)) {
            Map<String, Object> w = Util.obj(Keys.KIND, OWN_KIND, Keys.TEXT, Util.str(o, Keys.TEXT), "own", true, Keys.ID, Util.str(o, Keys.ID));
            if (Util.truthy(o, "scene_id")) w.put("scene_id", Util.str(o, "scene_id"));
            on.add(w);
        }
        return new Split(on, not);
    }

    /** A Catalog item's alerts by their kind. */
    static Split ofItem(Map<String, Object> item, List<Map<String, Object>> found) { return split(item, found, w -> Util.str(w, Keys.KIND)); }

    /** Puts them in a Catalog item's page copy: warnings (on), warnings_off (found, turned off). */
    static void out(Map<String, Object> o, Map<String, Object> item, List<Map<String, Object>> found) {
        Split s = ofItem(item, found);
        if (!s.on().isEmpty()) o.put(CatalogKeys.WARNINGS, s.on());
        if (!s.off().isEmpty()) o.put(CatalogKeys.WARNINGS_OFF, s.off());
    }

    /** What the studio finds about a sound or a video of the Catalog: its file is gone, or its licence asks for care. */
    static List<Map<String, Object>> ofFile(Map<String, Object> e, String what) {
        List<Map<String, Object>> out = new ArrayList<>();
        String file = Util.str(e, Keys.FILE);
        if (!file.isBlank() && !Files.isRegularFile(Config.ud().resolve(file)))
            out.add(Util.obj(Keys.KIND, "Missing file", Keys.TEXT, "Its file is gone, so " + what + ". Add it again, or pick another."));
        if (Util.truthy(e, "license_warning")) out.add(Util.obj(Keys.KIND, "Licence", Keys.TEXT, Util.str(e, "license_warning")));
        return out;
    }
}
