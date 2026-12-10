package pixelstudios.addons.autopilot.dao;

import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.dao.AddOnDao;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The script inbox's files.
 *
 * <pre>
 *   user-data/work/agent-scripts/&lt;name&gt;.json            waiting for review (one script per file)
 *   user-data/work/agent-scripts/done/&lt;name&gt;.json       made into a video ("video" = its id)
 *   user-data/work/agent-scripts/discarded/&lt;name&gt;.json  set aside by the owner
 * </pre>
 */
public final class ScriptInboxDao {
    private ScriptInboxDao() {}

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,120}\\.json");

    public static Path dir() { return AddOnDao.dir("agent-scripts"); }

    /** File names waiting for review, oldest first. */
    public static List<Path> files() {
        List<Path> out = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir(), "*.json")) {
            for (Path f : ds) if (Files.isRegularFile(f) && NAME.matcher(f.getFileName().toString()).matches()) out.add(f);
        } catch (IOException ignored) { /* no inbox yet */ }
        out.sort((a, b) -> {
            try { return Files.getLastModifiedTime(a).compareTo(Files.getLastModifiedTime(b)); } catch (IOException e) { return a.compareTo(b); }
        });
        return out;
    }

    /** The waiting script of this name, or null (also for a name that isn't a script file's). */
    public static Path file(String name) {
        if (!NAME.matcher(name).matches()) return null;
        Path f = dir().resolve(name);
        return Files.isRegularFile(f) ? f : null;
    }

    /** Moves a script to done/ or discarded/, adding {@code extra} to it when given. */
    public static void moveTo(Path f, String where, Map<String, Object> extra) throws IOException {
        Path dest = dir().resolve(where);
        Files.createDirectories(dest);
        Path target = dest.resolve(f.getFileName());
        if (Files.exists(target)) target = dest.resolve(f.getFileName().toString().replaceFirst("\\.json$", "") + "-" + U.hex(2) + ".json");
        if (extra != null) {
            Map<String, Object> m = StoreFiles.readJson(f, new LinkedHashMap<>());
            Map<String, Object> copy = new LinkedHashMap<>(m);
            copy.putAll(extra);
            Files.writeString(target, Json.pretty(copy));
            Files.delete(f);
        } else {
            Files.move(f, target, StandardCopyOption.REPLACE_EXISTING);
        }
        StoreChanges.REV.incrementAndGet();
    }
}
