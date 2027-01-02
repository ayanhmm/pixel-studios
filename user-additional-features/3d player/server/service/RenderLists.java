package pixelstudios.addons.player3d.service;

import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.Log;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * (2027-01-02, the owner: "looks, lands, towns, times of day, material presets… names and plain values") The 3D add-ons' lists
 * ({@code resources/configs/lists/3d-*.json} of this add-on and of the add-ons inside it) for a scene about to be rendered: the
 * renderer takes one page and nothing else, so the page's scripts find the same lists there ({@code globalThis.LISTS}) as in the
 * studio's page (/lists.js). Only the lists whose name starts with {@code 3d-}: the rest of the studio's lists stay out.
 */
public final class RenderLists {
    private RenderLists() {}

    /** The name every 3D list starts with. */
    static final String PREFIX = "3d-";

    /** One line of script that adds them to the page's lists. */
    static String script() {
        Map<String, Object> mine = new LinkedHashMap<>();
        for (Map.Entry<String, Map<String, Object>> e : Config.lists().entrySet()) if (e.getKey().startsWith(PREFIX)) mine.put(e.getKey(), e.getValue());
        return "globalThis.LISTS = Object.assign(globalThis.LISTS || {}, " + Json.write(mine) + ");\n";
    }

    /** (2027-01-02) At start: names in the log each entry the page will leave out (one with no id or no name), by file and field.
     *  The page skips such an entry; the rest of the list is used. What the values mean is checked by the unit tests (Lists3dTest). */
    public static void check() {
        for (Map.Entry<String, Map<String, Object>> e : Config.lists().entrySet()) {
            if (!e.getKey().startsWith(PREFIX)) continue;
            for (Map.Entry<String, Object> f : e.getValue().entrySet()) {
                if (!(f.getValue() instanceof List<?> l)) continue;
                for (Object o : l)
                    if (!(o instanceof Map<?, ?> m) || !(m.get("id") instanceof String id) || id.isBlank() || !(m.get("name") instanceof String n) || n.isBlank())
                        Log.warn("3D lists: configs/lists/" + e.getKey() + ".json (" + f.getKey() + "): an entry without an id or a name is left out: " + Json.write(o));
            }
        }
    }
}
