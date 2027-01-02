package pixelstudios.catalog;

import java.util.Collections;
import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.util.Keys;
import pixelstudios.addons.AddOnData;
import pixelstudios.store.StoreLoader;
import pixelstudios.config.Config;
import pixelstudios.util.Util;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Catalog → Templates → Movable aspects (2026-11-30): every named part a rigged drawing can have, so drawings and
 * movements agree on names. Each has an id (the part's name in the drawing: id="ps-&lt;id&gt;", or ps-&lt;id&gt;-&lt;position&gt;
 * when it has positions), a name, a description, tags (character, place, thing: what kind of drawing can have it) and
 * positions (a mouth open and closed: one drawn layer each; the first is its rest, shown unless a movement's "show" step
 * shows another, drawn as ps-&lt;id&gt; or ps-&lt;id&gt;-&lt;first&gt;; the others are hidden until shown). Faces (2026-12-01): eyes,
 * brows and mouth have expression positions. The drawing board offers a part as a layer only when it
 * is here with the drawing's kind among its tags.
 *
 * <p>Built-in ones ship with the app; the owner's are user-data/catalog/aspects/&lt;id&gt;.json. GET /aspects;
 * POST /aspects {id, name, description?, tags, positions?, pivot?}; DELETE /aspects/&lt;id&gt;.
 */
public final class Aspects {
    private Aspects() {}

    public static final List<String> KINDS = List.of("character", "place", "thing");
    public static final List<String> PIVOTS = List.of("top", "bottom", "centre", "left", "right");
    private static final Map<String, Map<String, Object>> own = new LinkedHashMap<>();
    /** The owner's own, by id, as loaded. Read-only: changed with putMine and removeMine. */
    public static final Map<String, Map<String, Object>> MINE = Collections.unmodifiableMap(own);

    public static void putMine(String id, Map<String, Object> entry) { own.put(id, entry); }

    /** What was there, or null. */
    public static Map<String, Object> removeMine(String id) { return own.remove(id); }

    public static Path dir() { return Config.ud().resolve("catalog").resolve("aspects"); }

    /** The studio's own parts (2027-01-02: files, configs/catalog/aspects/&lt;id&gt;.json, read by Config.builtinCards). */
    static List<Map<String, Object>> studio() { return Config.builtinCards("aspects"); }

    public static void load() {
        own.clear();
        StoreLoader.loadDir(dir(), "id", own, "the movable aspects");
    }

    /** The studio's own parts, and the installed add-ons' (the 3D player's, of type "3d"). */
    static List<Map<String, Object>> builtins() {
        List<Map<String, Object>> out = new ArrayList<>(studio());
        out.addAll(AddOnData.aspects());
        return out;
    }
    public static Map<String, Object> builtin(String id) { for (Map<String, Object> b : builtins()) if (Util.str(b, Keys.ID).equals(id)) return b; return null; }
    private static Map<String, Object> typed(Map<String, Object> m) { Map<String, Object> o = new LinkedHashMap<>(m); o.put(Keys.TYPE, Movements.typeOf(m)); return o; }

    /** A part as it is now: a built-in one as the owner changed it (kept in a file of its id), else as built. */
    public static Map<String, Object> get(String id) {
        Map<String, Object> b = builtin(id), m = MINE.get(id);
        if (b != null && m != null) { Map<String, Object> o = typed(m); o.put(Keys.BUILTIN, true); o.put(Keys.EDITED, true); return o; }
        if (b != null) return typed(b);
        if (m == null) return null;
        Map<String, Object> o = typed(m); o.put(Keys.BUILTIN, false); return o;
    }

    public static List<Object> list() {
        List<Object> out = new ArrayList<>();
        for (String id : MINE.keySet()) if (builtin(id) == null) out.add(get(id));
        for (Map<String, Object> b : builtins()) out.add(get(Util.str(b, Keys.ID)));
        return out;
    }

}
