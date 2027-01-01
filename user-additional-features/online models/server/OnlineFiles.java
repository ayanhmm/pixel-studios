package pixelstudios.addons.onlinemodels;

import pixelstudios.addons.AddOns;
import pixelstudios.config.Config;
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
 * owner connected: entries.json and keys.json (readable only by the owner; never sent to the page or written into a log) in
 * the add-on's own user-data/online-models/; a studio running on other data keeps them in that data folder instead.
 */
final class OnlineFiles {
    private OnlineFiles() {}

    static final String ADDON = "online-models", ENTRIES = "entries.json", KEYS = "keys.json";
    static final Object LOCK = new Object();

    static Path dir() {
        Path real = Config.app().resolve("user-data").toAbsolutePath().normalize();
        if (Config.ud().toAbsolutePath().normalize().equals(real)) return AddOns.folder(ADDON).resolve("user-data").resolve(ADDON);
        return Config.ud().resolve(ADDON);
    }

    /** Every model that comes with the app, in the order of its folders' names. */
    static List<Map<String, Object>> definitions() {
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

    /** One value of a file, or none (null); the keys' file is the owner's alone from the moment it exists. */
    static void put(String name, String id, Object value) {
        synchronized (LOCK) {
            Map<String, Object> all = read(name);
            if (value == null) all.remove(id); else all.put(id, value);
            Path p = dir().resolve(name);
            try {
                Files.createDirectories(p.getParent());
                Path tmp = p.resolveSibling(name + ".tmp-" + Util.hex(3));
                if (name.equals(KEYS)) PrivateFile.create(tmp);
                Files.writeString(tmp, Json.pretty(all));
                PrivateFile.replace(tmp, p);
                StoreChanges.bump();   // the page gets its list again
            } catch (IOException e) { throw new UncheckedIOException(e); }
        }
    }

    static String key(String id) { return Util.str(read(KEYS), id); }
}
