package pixelstudios.connections;

import pixelstudios.config.Config;
import pixelstudios.util.Json;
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

/**
 * Every connection's key, in one file (2027-01-01, the owner: "Keep every connection's key … in user-data/keys/keys.json, through one
 * core class that add-ons ask"). One entry per connection, named by whoever owns it ({@code autopilot/<provider>},
 * {@code online-models/<model>}); an entry holds one key or a list of them, in the order they are tried.
 *
 * <p>The file is the owner's alone from the moment it exists, is written whole and put in place in one step, and is in the
 * data folder the studio runs on, so a scratch copy or a test has its own. A key is never returned to the page, written into
 * a log, an error, a backup (backups name their own folders, and {@code keys/} is none of them) or git ({@code user-data/} is
 * ignored). YouTube and Instagram sign-ins stay in {@code accounts/} and {@code youtube-client.json}: this class never opens them.
 */
public final class KeysFile {
    private KeysFile() {}

    public static final String FOLDER = "keys", FILE = "keys.json";
    /** The longest a connection's name may be. */
    private static final int LONGEST_NAME = 200;
    private static final Object LOCK = new Object();

    public static Path file() { return Config.ud().resolve(FOLDER).resolve(FILE); }

    /** A connection's keys, in order; none when it has none. */
    public static List<String> list(String connection) {
        Object v = read().get(connection);
        List<String> out = new ArrayList<>();
        if (v instanceof List<?> l) { for (Object o : l) if (o != null && !String.valueOf(o).isBlank()) out.add(String.valueOf(o).strip()); }
        else if (v != null && !String.valueOf(v).isBlank()) out.add(String.valueOf(v).strip());
        return out;
    }

    /** Its first key, or "". */
    public static String first(String connection) { List<String> l = list(connection); return l.isEmpty() ? "" : l.get(0); }

    public static boolean has(String connection) { return !first(connection).isEmpty(); }

    public static int count(String connection) { return list(connection).size(); }

    /** Its keys from now; an empty list takes the connection out of the file. */
    public static void set(String connection, List<String> keys) {
        name(connection);
        synchronized (LOCK) {
            Map<String, Object> all = read();
            List<String> clean = new ArrayList<>();
            for (String k : keys) if (k != null && !k.isBlank() && !clean.contains(k.strip())) clean.add(k.strip());
            if (clean.isEmpty()) all.remove(connection); else all.put(connection, clean.size() == 1 ? clean.get(0) : new ArrayList<Object>(clean));
            write(all);
        }
    }

    /** One key alone, or none (null or blank). */
    public static void put(String connection, String key) { set(connection, key == null ? List.of() : List.of(key)); }

    public static void remove(String connection) { set(connection, List.of()); }

    /** Every connection whose name starts so, for an owner that lists its own. */
    public static List<String> named(String start) {
        List<String> out = new ArrayList<>();
        for (String k : read().keySet()) if (k.startsWith(start)) out.add(k);
        return out;
    }

    /**
     * Brings an older file of keys in, once (run at start by the add-on that had it): each of its entries becomes the connection
     * {@code start + name}, unless that one has keys already. The old file is deleted only after the new one was read back and
     * holds every key it held. Answers how many were moved; nothing is said of the keys themselves.
     */
    public static int moveIn(Path old, String start) {
        if (!Files.isRegularFile(old)) return 0;
        synchronized (LOCK) {
            Map<String, Object> was;
            try { was = Util.map(Json.parse(Files.readString(old))); }
            catch (IOException | RuntimeException e) { Log.warn("Keys: " + old.getFileName() + " can't be read, so it is left where it is (" + e.getClass().getSimpleName() + ")"); return 0; }
            Map<String, Object> all = read();
            int moved = 0;
            for (Map.Entry<String, Object> e : was.entrySet()) {
                String to = start + e.getKey();
                if (e.getKey().isBlank() || to.length() > LONGEST_NAME || all.containsKey(to)) continue;
                all.put(to, e.getValue());
                moved++;
            }
            if (moved > 0) write(all);
            Map<String, Object> now = read();
            for (Map.Entry<String, Object> e : was.entrySet())
                if (!e.getKey().isBlank() && !now.containsKey(start + e.getKey())) { Log.warn("Keys: not every key of " + old.getFileName() + " was written, so it is left where it is"); return moved; }
            try { Files.delete(old); }
            catch (IOException e) { Log.warn("Keys: " + old.getFileName() + " was copied but can't be deleted (" + e.getClass().getSimpleName() + ")"); }
            if (moved > 0) Log.info("Keys: " + moved + " connection" + (moved == 1 ? "" : "s") + " moved into " + FOLDER + "/" + FILE);
            return moved;
        }
    }

    // ------------------------------------------------------------ the file
    private static void name(String connection) {
        if (connection == null || connection.isBlank() || connection.length() > LONGEST_NAME) throw new IllegalArgumentException("A connection's name is 1 to " + LONGEST_NAME + " characters.");
    }

    private static Map<String, Object> read() {
        Path p = file();
        if (!Files.isRegularFile(p)) return new LinkedHashMap<>();
        try { return Util.map(Json.parse(Files.readString(p))); }
        catch (IOException | RuntimeException e) { Log.warn("Keys: " + FILE + " can't be read (" + e.getClass().getSimpleName() + ")"); return new LinkedHashMap<>(); }   // never its text
    }

    private static void write(Map<String, Object> all) {
        Path p = file();
        try {
            Files.createDirectories(p.getParent());
            Path tmp = p.resolveSibling(FILE + ".tmp-" + Util.hex(3));
            PrivateFile.create(tmp);   // the owner's alone before a key is in it
            Files.writeString(tmp, Json.pretty(all));
            PrivateFile.replace(tmp, p);
            PrivateFile.ownerOnly(p);
        } catch (IOException e) { throw new UncheckedIOException(new IOException("The keys can't be saved (" + e.getClass().getSimpleName() + ")")); }
    }
}
