package pixelstudios.addons.studiopacks.dao;

import pixelstudios.addons.AddOns;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * The packs' files: {@code user-studio-packs/<pack>/manifest.json} (name, description, version, licence, by, credits and
 * items: [{kind, ref, title, group?, data}]). Text cards sit inside the manifest; {@code files/} beside it is kept for the
 * pictures and sounds that come later. A pack that can't be read is left out and named in the problems.
 * (2026-12-24, owner's rule: user data only in user-data/) The starter packs stay in {@code user-studio-packs/} (committed);
 * what a user makes, and a changed starter pack (its tags), is written to {@code user-data/packs/<pack>/}. Both folders are read, the
 * user's copy wins, and only the user's own copy can be deleted.
 */
public final class PackDao {
    public static final String DIR = "user-studio-packs", MANIFEST = "manifest.json";
    private static final long MAX_PACK = 20_000_000;

    public static final String USER_DIR = "packs";
    private final Supplier<Path> starter, user;

    public PackDao() { this(() -> AddOns.folder("studio-packs").resolve(DIR), () -> AddOns.folder("studio-packs").resolve("user-data").resolve(USER_DIR)); }

    /** Packs in two given folders (a test's own). */
    public PackDao(Supplier<Path> starter, Supplier<Path> user) { this.starter = starter; this.user = user; }

    private static Path under(Path root, String id) {
        if (id == null || !id.matches("[a-z0-9][a-z0-9-]{0,60}")) return null;
        Path p = root.resolve(id).normalize();
        return p.startsWith(root.normalize()) ? p : null;
    }

    /** The folder a pack is read from (the user's copy when there is one, else the starter's), or null for an id that isn't a plain folder name. */
    public Path folder(String id) {
        Path u = under(user.get(), id);
        return u != null && Files.isDirectory(u) ? u : under(starter.get(), id);
    }

    /** The starter pack's folder of that id (where its files/ are, even when the user has changed its tags), or null. */
    public Path starterFolder(String id) { return under(starter.get(), id); }

    /** Whether this pack is a starter one, with no copy of the user's: it can't be deleted. */
    public boolean starterOnly(String id) {
        Path u = under(user.get(), id), s = under(starter.get(), id);
        return s != null && Files.isDirectory(s) && (u == null || !Files.isDirectory(u));
    }

    /** Every readable pack, in order of name; what's wrong with the others goes in problems. */
    public List<Map<String, Object>> all(List<Object> problems) {
        List<Map<String, Object>> out = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (Path root : List.of(user.get(), starter.get())) {   // the user's own first: it wins over a starter pack of the same id
            if (!Files.isDirectory(root)) continue;
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(root)) {
                for (Path f : ds) {
                    if (f.getFileName().toString().startsWith(".") || !Files.isDirectory(f) || seen.contains(f.getFileName().toString())) continue;
                    try { Map<String, Object> m = read(f); if (m != null) { out.add(m); seen.add(f.getFileName().toString()); } else problems.add("“" + f.getFileName() + "” has no " + MANIFEST + "."); }
                    catch (Exception e) { problems.add("“" + f.getFileName() + "” can't be read: " + e.getMessage()); }
                }
            } catch (IOException e) { problems.add("The packs folder can't be read: " + e.getMessage()); }
        }
        out.sort(Comparator.comparing(m -> Util.str(m, "name").toLowerCase()));
        return out;
    }

    public Map<String, Object> get(String id) throws IOException {
        Path f = folder(id);
        return f == null || !Files.isDirectory(f) ? null : read(f);
    }

    private Map<String, Object> read(Path dir) throws IOException {
        Path m = dir.resolve(MANIFEST);
        if (!Files.isRegularFile(m)) return null;
        if (Files.size(m) > MAX_PACK) throw new IOException("it is too big");
        Map<String, Object> pack = Json.parseObject(Files.readString(m, StandardCharsets.UTF_8));
        pack.put("id", dir.getFileName().toString());
        return pack;
    }

    public boolean exists(String id) { Path f = folder(id); return f != null && Files.isDirectory(f); }

    public void write(String id, Map<String, Object> pack) throws IOException {
        Path dir = under(user.get(), id);   // always the user's folder
        if (dir == null) throw new IOException("that isn't a name a pack can have");
        String text = Json.pretty(pack);
        if (text.length() > MAX_PACK) throw new IOException("the pack is too big (" + text.length() / 1_000_000 + " MB)");
        Files.createDirectories(dir);
        Path tmp = dir.resolve(MANIFEST + ".tmp");
        Files.writeString(tmp, text, StandardCharsets.UTF_8);
        Files.move(tmp, dir.resolve(MANIFEST), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    /** Deletes the user's own pack (never a starter one). */
    public boolean delete(String id) throws IOException {
        Path dir = under(user.get(), id);
        if (dir == null || !Files.isDirectory(dir)) return false;
        try (Stream<Path> s = Files.walk(dir)) { for (Path p : (Iterable<Path>) s.sorted(Comparator.reverseOrder())::iterator) Files.delete(p); }
        return true;
    }
}
