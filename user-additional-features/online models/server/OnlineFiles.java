package pixelstudios.addons.onlinemodels;

import pixelstudios.addons.AddOns;
import pixelstudios.config.Config;
import pixelstudios.connections.KeysFile;
import pixelstudios.store.StoreChanges;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Log;
import pixelstudios.util.PrivateFile;
import pixelstudios.util.Util;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * The add-on's files. What can be connected: user-accessible-models/&lt;name&gt;/online-model.json, which comes with the app. What the
 * owner connected: entries.json in the add-on's own user-data/online-models/, and their keys in the studio's one file of keys
 * ({@link KeysFile}: readable only by the owner; never sent to the page or written into a log); a studio running on other data keeps them in that data folder instead.
 */
final class OnlineFiles {
    private OnlineFiles() {}

    static final String ADDON = "online-models", ENTRIES = "entries.json", OLD_KEYS = "keys.json";
    /** Its models' keys are the connections online-models/&lt;model&gt; in the studio's one file of keys (2027-01-01). */
    static final String KEYS = "online-models/";
    static final Object LOCK = new Object();

    static Path dir() {
        Path real = Config.app().resolve("user-data").toAbsolutePath().normalize();
        if (Config.ud().toAbsolutePath().normalize().equals(real)) return AddOns.folder(ADDON).resolve("user-data").resolve(ADDON);
        return Config.ud().resolve(ADDON);
    }

    /** Every model that comes with the app, in the order of its folders' names. */
    static List<Map<String, Object>> definitions() {
        long now = System.currentTimeMillis();
        List<Map<String, Object>> kept = cached;
        if (kept != null && now - cachedAt < 2000) return kept;   // read many times a request (whose key each model uses)
        List<Map<String, Object>> fresh = List.copyOf(readDefinitions());
        cached = fresh;
        cachedAt = now;
        return fresh;
    }

    private static volatile List<Map<String, Object>> cached;
    private static volatile long cachedAt;

    private static List<Map<String, Object>> readDefinitions() {
        List<Map<String, Object>> out = new ArrayList<>();
        try (Stream<Path> folders = Files.list(AddOns.folder(ADDON).resolve("user-accessible-models"))) {
            for (Path f : folders.sorted().toList()) {
                Path file = f.resolve("online-model.json");
                if (Files.isRegularFile(file)) out.add(Util.map(Json.parse(Files.readString(file))));
            }
        } catch (IOException | RuntimeException e) { Log.warn("Online models: the list can't be read: " + e.getMessage()); }
        return out;
    }

    static Map<String, Object> definition(String id) {
        for (Map<String, Object> d : definitions()) if (Util.str(d, Keys.ID).equals(id)) return d;
        return null;
    }

    static Map<String, Object> read(String name) {
        synchronized (LOCK) {
            Path p = dir().resolve(name);
            if (!Files.isRegularFile(p)) return new LinkedHashMap<>();
            try { return Util.map(Json.parse(Files.readString(p))); }
            catch (IOException | RuntimeException e) { Log.warn("Online models: " + name + " can't be read (" + e.getClass().getSimpleName() + ")"); return new LinkedHashMap<>(); }   // never its text: it may hold a key
        }
    }

    /** One value of a file, or none (null). */
    static void put(String name, String id, Object value) {
        Path p = dir().resolve(name);
        synchronized (LOCK) {
            Map<String, Object> all = read(name);
            if (value == null) all.remove(id); else all.put(id, value);
            try {
                Files.createDirectories(p.getParent());
                Path tmp = p.resolveSibling(name + ".tmp-" + Util.hex(3));
                Files.writeString(tmp, Json.pretty(all));
                PrivateFile.replace(tmp, p);
            } catch (IOException e) { throw new UncheckedIOException(e); }
        }
        // (2027-01-01) the page gets its list again: a file outside reels/ moves the base, so the next outline is whole
        // (a plain bump only sent the live parts, and a model just connected didn't show until the page was reloaded).
        // Outside this add-on's lock, since touch takes the studio's.
        StoreChanges.touch(p);
    }

    static String key(String id) { return KeysFile.first(KEYS + keyName(id)); }
    static boolean hasKey(String id) { return KeysFile.has(KEYS + keyName(id)); }
    static void putKey(String id, String key) { KeysFile.put(KEYS + keyName(id), key); }

    /**
     * Whose key a model uses: its definition's "key_id" when models of one company share a key (MiniMax, Bria and VEED on
     * fal.ai; ElevenLabs' voices and music; Google's models other than its voices), else its own id.
     */
    static String keyName(String id) {
        Map<String, Object> d = definition(id);
        String shared = d == null ? "" : Util.str(d, "key_id");
        return shared.matches("[a-z0-9-]{1,40}") ? shared : id;
    }

    /** Whether another connected model shares this one's key (so removing this one keeps the key). */
    static boolean keyShared(String id) {
        String name = keyName(id);
        for (String other : read(ENTRIES).keySet()) if (!other.equals(id) && keyName(other).equals(name)) return true;
        return false;
    }

    /** The keys of before, in this add-on's own keys.json: moved once, at start. */
    static void moveOldKeys() { KeysFile.moveIn(dir().resolve(OLD_KEYS), KEYS); }
}
