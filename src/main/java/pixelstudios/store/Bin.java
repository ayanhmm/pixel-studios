package pixelstudios.store;

import pixelstudios.util.Log;
import pixelstudios.util.Keys;
import pixelstudios.config.Config;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Recently deleted (Settings → Recently deleted): what's deleted in the studio isn't removed from the Mac straight
 * away. Its files are moved into user-data/work/bin/&lt;id&gt;/files/ (at their own paths inside user-data/), with
 * item.json saying what it was. From there it can be restored (the files go back and the studio reads them again) or
 * deleted for good. Nothing leaves the bin by itself.
 *
 * <p>GET /bin → {items: [{id, kind, name, deleted, bytes, files}], bytes}; POST /bin/restore {ids} and
 * POST /bin/delete {ids} → {done: [ids], failed: [{id, name, error}]}. Runs under Store.LOCK.
 */
public final class Bin {
    private Bin() {}

    public static Path dir() { return Layout.dir("bin"); }

    /** Moves these files and folders (the ones that exist, inside user-data/) into the bin as one item. */
    /** … and returns the new item's id (null when nothing was moved, so nothing was kept). */
    public static String put(String kind, String name, List<Path> paths, Map<String, Object> meta) {
        String id = "d-" + Util.hex(4);
        Path item = dir().resolve(id);
        List<Object> moved = new ArrayList<>();
        try {
            for (Path p : paths) {
                if (p == null) continue;
                Path abs = p.toAbsolutePath().normalize();
                Path root = Config.ud().toAbsolutePath().normalize(), bin = dir().toAbsolutePath().normalize();
                if (!abs.startsWith(root) || abs.equals(root) || abs.startsWith(bin) || bin.startsWith(abs) || !Files.exists(abs)) continue;   // only things inside user-data, never a folder holding the bin
                String rel = Store.udRel(abs);
                if (moved.contains(rel)) continue;
                StoreFiles.forget(abs);   // nothing waiting to be saved may bring it back
                Path to = item.resolve("files").resolve(rel);
                Files.createDirectories(to.getParent());
                Files.move(abs, to);
                moved.add(rel);
                StoreChanges.touch(abs);
            }
        } catch (IOException e) { Log.warn("Couldn't move into Recently deleted: " + e.getMessage()); }
        if (moved.isEmpty() && !"card".equals(kind) && !"video-card".equals(kind) && !"voice-preset".equals(kind)) return null;   // (a card with no picture of its own is still kept, to restore; a voice preset is only its settings)
        StoreFiles.writeJson(item.resolve("item.json"), Util.obj(Keys.ID, id, Keys.KIND, kind, Keys.NAME, name.isBlank() ? kind : name.strip(),
                Keys.DELETED, Util.stamp(), Keys.FILES, moved, Keys.META, meta == null ? Util.obj() : meta));
        return id;
    }

    /** Where a file inside user-data/ is now if a bin item holds it (it, or a folder it's in, was deleted), else null.
     *  (code review 2026-12-08 #29: an upload that ends after its video was deleted keeps its post record there.) */
    public static Path binned(Path original) {
        String rel = Store.udRel(original.toAbsolutePath().normalize());
        for (Map<String, Object> x : items())
            for (Object o : Util.list(x.get(Keys.FILES))) {
                String f = String.valueOf(o);
                if (rel.equals(f) || rel.startsWith(f + "/")) return dir().resolve(Util.str(x, Keys.ID)).resolve("files").resolve(rel);
            }
        return null;
    }

    /** A file named by its path inside user-data/, or null when there's none. */
    public static Path ud(String rel) { return rel == null || rel.isBlank() ? null : Config.ud().resolve(rel); }


    public static List<Map<String, Object>> items() {
        List<Map<String, Object>> out = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir(), Files::isDirectory)) {
            for (Path d : ds) {
                Map<String, Object> x = StoreFiles.readJson(d.resolve("item.json"));
                if (x == null || !Util.truthy(x, Keys.ID)) continue;
                x = new LinkedHashMap<>(x);
                x.put(Keys.BYTES, size(d.resolve("files")));
                out.add(x);
            }
        } catch (IOException ignored) { /* the bin is empty */ }
        out.sort((a, b) -> Util.str(b, Keys.DELETED).compareTo(Util.str(a, Keys.DELETED)));
        return out;
    }

    static long size(Path p) {
        try (Stream<Path> s = Files.walk(p)) {
            return s.filter(Files::isRegularFile).mapToLong(f -> { try { return Files.size(f); } catch (IOException e) { return 0; } }).sum();
        } catch (IOException e) { return 0; }
    }







}
