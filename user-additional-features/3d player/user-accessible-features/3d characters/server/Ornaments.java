package pixelstudios.addons.player3d.characters;

import pixelstudios.addons.player3d.api.Player3dKeys;
import pixelstudios.catalog.api.CatalogFiles;
import pixelstudios.config.Config;
import pixelstudios.store.Store;
import pixelstudios.store.StoreFiles;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Ornaments (2026-12-11): saved 3D props put on a character. A spec lists them as {@code ornaments: [{prop (the prop's
 * picture id), name, at, side, x, y, z, rx, ry, rz, size}]}; the converter copies each prop into the character's .glb as a
 * child of a bone. Here: which file each prop is (a spec never names a file itself), what's wrong with a list, and the
 * remembered places: where each prop last sat, so the next character starts there
 * ({@code user-data/3d-characters/ornament-places.json}).
 */
final class Ornaments {
    private Ornaments() {}

    static final String LIST = "ornaments", PROP = "prop", AT = "at", SIDE = "side";
    static final int MOST = 12;
    static final List<String> POINTS = List.of("head", "face", "neck", "chest", "back", "waist", "wrist", "hand", "ankle");
    private static final List<String> SIDED = List.of("wrist", "hand", "ankle");
    /** Each number and the furthest it may be from 0. */
    private static final Map<String, Double> NUMBERS = Map.of("x", 200.0, "y", 200.0, "z", 200.0, "rx", 360.0, "ry", 360.0, "rz", 360.0, "size", 20.0);

    /** What's wrong with a spec's ornaments, or null. */
    static String error(Map<String, Object> spec) {
        Object raw = spec.get(LIST);
        if (raw == null) return null;
        if (!(raw instanceof List<?> list) || list.size() > MOST) return "ornaments is a list of at most " + MOST;
        for (Object o : list) {
            Map<String, Object> m = Util.map(o);
            if (Util.str(m, PROP).isEmpty()) return "each ornament has a prop (the picture id of a saved 3D prop)";
            if (!POINTS.contains(Util.str(m, AT))) return "an ornament's at is one of " + String.join(", ", POINTS);
            if (m.get(SIDE) != null && !List.of("", "l", "r").contains(Util.str(m, SIDE))) return "an ornament's side is l or r";
            for (var n : NUMBERS.entrySet())
                if (m.get(n.getKey()) != null && !(m.get(n.getKey()) instanceof Number v && Math.abs(v.doubleValue()) <= n.getValue()))
                    return "an ornament's " + n.getKey() + " is a number from " + -n.getValue().intValue() + " to " + n.getValue().intValue();
        }
        return null;
    }

    /** The .glb of each prop the spec uses that is still saved: {prop id: its full path}. */
    static Map<String, Object> files(Map<String, Object> spec) {
        Map<String, Object> out = new LinkedHashMap<>();
        Path models = CatalogFiles.get().picturesDir().resolve(Player3dKeys.MODELS_FOLDER).normalize();
        synchronized (Store.LOCK) {
            for (Map<String, Object> o : Util.maps(spec.get(LIST))) {
                Map<String, Object> e = Store.IMAGES.get(Util.str(o, PROP));
                if (e == null || !Util.truthy(e, Keys.MODEL) || Util.truthy(e, Player3dKeys.CHARACTER_SPEC)) continue;   // (a character isn't worn)
                Path f = Config.ud().resolve(Util.str(e, Keys.MODEL)).normalize();
                if (f.startsWith(models) && Files.isRegularFile(f)) out.put(Util.str(o, PROP), f.toString());
            }
        }
        return out;
    }

    /** What changes when a prop used by the spec changes (so a body already made isn't handed out again). */
    static String stamp(Map<String, Object> files) throws IOException {
        StringBuilder s = new StringBuilder();
        for (var e : files.entrySet()) {
            Path f = Path.of(String.valueOf(e.getValue()));
            s.append(e.getKey()).append(f.getFileName()).append(Files.size(f)).append('/').append(Files.getLastModifiedTime(f).toMillis());
        }
        return s.toString();
    }

    /** The names of the spec's ornaments whose prop isn't saved any more. */
    static List<Object> missing(Map<String, Object> spec, Map<String, Object> files) {
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> o : Util.maps(spec.get(LIST)))
            if (!files.containsKey(Util.str(o, PROP))) out.add(Util.str(o, Keys.NAME).isEmpty() ? Util.str(o, PROP) : Util.str(o, Keys.NAME));
        return out;
    }

    private static Path placesFile() { return Config.ud().resolve("3d-characters").resolve("ornament-places.json"); }

    /** {prop id: {last: spot, spots: {spot: {x, y, z, rx, ry, rz, size}}}}; a spot is "head", or "wrist-l" where there are two. */
    static Map<String, Object> places() {
        synchronized (Store.LOCK) { return Util.map(StoreFiles.readJson(placesFile(), Util.obj()).get(LIST)); }
    }

    /** A character was saved: where each of its ornaments sits is remembered for the next one. */
    static void remember(Map<String, Object> spec) {
        List<Map<String, Object>> worn = Util.maps(spec.get(LIST));
        if (worn.isEmpty()) return;
        synchronized (Store.LOCK) {
            Map<String, Object> all = new LinkedHashMap<>(places());
            for (Map<String, Object> o : worn) {
                String at = Util.str(o, AT), spot = SIDED.contains(at) ? at + "-" + (Util.str(o, SIDE).equals("l") ? "l" : "r") : at;
                Map<String, Object> mine = new LinkedHashMap<>(Util.map(all.get(Util.str(o, PROP))));
                Map<String, Object> spots = new LinkedHashMap<>(Util.map(mine.get("spots")));
                Map<String, Object> where = new LinkedHashMap<>();
                for (String k : List.of("x", "y", "z", "rx", "ry", "rz", "size")) where.put(k, o.get(k) instanceof Number n ? n : k.equals("size") ? 1 : 0);
                spots.put(spot, where);
                mine.put("spots", spots);
                mine.put("last", spot);
                all.put(Util.str(o, PROP), mine);
            }
            StoreFiles.writeJson(placesFile(), Util.obj(LIST, all));
        }
    }
}
