package pixelstudios.addons.devtests.dao;

import pixelstudios.addons.devtests.api.TestStudioKeys;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Log;
import pixelstudios.util.PrivateFile;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * The cases' files: {@code test-cases/<area>.json} ({cases: [...]}) come with the add-on; {@code user-data/cases/<id>.json} are the
 * user's own, and win over one that comes with it and has the same id. {@code user-data/folders.json} keeps folders with nothing in them yet.
 */
public final class TestCaseDao {
    private final Supplier<Path> builtIn, user;

    public TestCaseDao(Supplier<Path> builtIn, Supplier<Path> user) { this.builtIn = builtIn; this.user = user; }

    public static boolean isId(String id) { return id != null && id.matches("[a-z0-9][a-z0-9-]{1,80}"); }

    /** The cases that come with the add-on, by id, in their files' order. */
    public Map<String, Map<String, Object>> builtIn() {
        Map<String, Map<String, Object>> out = new LinkedHashMap<>();
        for (Path f : json(builtIn.get())) for (Map<String, Object> c : Util.maps(read(f).get(TestStudioKeys.CASES))) if (isId(Util.str(c, Keys.ID))) out.putIfAbsent(Util.str(c, Keys.ID), c);
        return out;
    }

    /** The user's own cases by id, deleted ones too. */
    public Map<String, Map<String, Object>> own() {
        Map<String, Map<String, Object>> out = new LinkedHashMap<>();
        for (Path f : json(user.get().resolve(TestStudioKeys.CASES))) { Map<String, Object> c = read(f); if (isId(Util.str(c, Keys.ID))) out.put(Util.str(c, Keys.ID), c); }
        return out;
    }

    public void save(Map<String, Object> c) throws IOException { write(file(Util.str(c, Keys.ID)), c); }

    public void delete(String id) throws IOException { Files.deleteIfExists(file(id)); }

    /** Folders the user made, those with nothing in them too. */
    public List<String> folders() { return new ArrayList<>(Util.list(read(user.get().resolve("folders.json")).get(TestStudioKeys.FOLDERS)).stream().map(String::valueOf).toList()); }

    public void saveFolders(List<String> list) throws IOException { write(user.get().resolve("folders.json"), Util.obj(TestStudioKeys.FOLDERS, new ArrayList<Object>(list))); }

    private Path file(String id) throws IOException {
        if (!isId(id)) throw new IOException("that isn't a test case's id");
        return user.get().resolve(TestStudioKeys.CASES).resolve(id + ".json");
    }

    private static List<Path> json(Path dir) {
        List<Path> out = new ArrayList<>();
        if (Files.isDirectory(dir)) try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.json")) { ds.forEach(out::add); } catch (IOException e) { Log.warn("Test cases: " + e.getMessage()); }
        out.sort(null);
        return out;
    }

    static Map<String, Object> read(Path f) {
        if (!Files.isRegularFile(f)) return Util.obj();
        try { return Json.parseObject(Files.readString(f)); }
        catch (IOException | IllegalArgumentException e) { Log.warn("Dev test studio: " + f.getFileName() + " can't be read: " + e.getMessage()); return Util.obj(); }
    }

    static void write(Path f, Map<String, Object> m) throws IOException {
        Files.createDirectories(f.getParent());
        Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
        Files.writeString(tmp, Json.pretty(m));
        PrivateFile.replace(tmp, f);
    }
}
