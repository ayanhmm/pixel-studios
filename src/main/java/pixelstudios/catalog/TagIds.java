package pixelstudios.catalog;

import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.Log;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * (2026-12-21, owner) Every tag has an id of its own (tag-3f9a0c1b7e2d4a56), so an address that filters by tags names them by id,
 * not by their words: ?filters=tags:tag-…|tag-… stays short and the same whatever the tag says. Items keep their tags as words
 * (nothing old is rewritten); this file only pairs each tag's words with its id, in user-data/settings/tag-ids.json. A tag gets
 * its id the first time the page asks for it, and keeps it. Addresses written before then, with the words, still work.
 */
public final class TagIds {
    private TagIds() {}

    /** At most this many tags are given ids in one go, and a tag longer than MAX_LEN characters gets none. */
    public static final int MAX_ASK = 200, MAX_LEN = 80;

    private static Path file() { return Config.ud().resolve("settings").resolve("tag-ids.json"); }

    /** Every tag with an id so far: its words → its id. */
    public static synchronized Map<String, String> all() {
        Map<String, String> out = new LinkedHashMap<>();
        Path f = file();
        if (!Files.isRegularFile(f)) return out;
        try {
            Util.map(Util.map(Json.parse(Files.readString(f))).get("ids")).forEach((k, v) -> {
                if (v instanceof String s && s.matches("tag-" + Util.ID_TAIL)) out.put(k, s);
            });
        } catch (IOException | RuntimeException e) {
            Log.warn("Tag ids: " + f.getFileName() + " can't be read: " + e.getMessage());
        }
        return out;
    }

    /** The ids of these tags, giving a new id to each that has none yet (and saving them). */
    public static synchronized Map<String, String> of(Collection<String> names) throws IOException {
        Map<String, String> known = all(), out = new LinkedHashMap<>();
        boolean added = false;
        int n = 0;
        for (String t : names) {
            if (t == null || t.isBlank() || t.length() > MAX_LEN || ++n > MAX_ASK) continue;
            String id = known.get(t);
            if (id == null) {
                do id = Util.newId("tag"); while (known.containsValue(id));
                known.put(t, id);
                added = true;
            }
            out.put(t, id);
        }
        if (added) save(known);
        return out;
    }

    private static void save(Map<String, String> ids) throws IOException {
        Path f = file();
        Files.createDirectories(f.getParent());
        Path tmp = f.resolveSibling(".tag-ids.json.tmp");
        Files.writeString(tmp, Json.pretty(Util.obj("ids", ids)));
        Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
}
