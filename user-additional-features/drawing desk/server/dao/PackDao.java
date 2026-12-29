package pixelstudios.addons.drawingdesk.dao;

import pixelstudios.addons.AddOns;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * The packs' files in the add-on's folder user-readymade-shapes/, and the index kept beside each pack. A pack is either
 * one file, {@code <pack>.json} with every shape inside it (easy to hand around), or (2026-12-16, owner: "a package folder
 * with one json for each object") a folder {@code <pack>/} with {@code pack.json} (name, for, order, note and its categories,
 * each naming its folder) and one {@code <shape>.json} per shape in each category's folder. The studio's own packs are
 * folders; a pack file still reads as before. A pack's name is the same either way ({@code characters.json} for the folder
 * {@code characters/}), and when both are there the folder is used.
 */
public final class PackDao {
    private static final String SHAPES = "user-readymade-shapes", IMPORTED = "imported-shapes", PACK = "pack.json";
    private static final long MAX_PACK = 20_000_000, MAX_SHAPE = 2_000_000;
    private static final int MOST_SHAPES = 2000;

    private final Supplier<Path> root, imported;   // imported (2026-12-24): packs brought in from Studio packs, in this add-on's user-data/

    /** The installed drawing desk's own shapes. */
    public PackDao() { this(() -> AddOns.folder("drawing-desk").resolve(SHAPES), () -> AddOns.folder("drawing-desk").resolve("user-data").resolve(IMPORTED)); }

    /** The shapes in a given folder. */
    public PackDao(Supplier<Path> root) { this(root, null); }

    /** Shapes in two folders: its own, and the ones imported (a pack of the same name in its own folder wins). */
    public PackDao(Supplier<Path> root, Supplier<Path> imported) { this.root = root; this.imported = imported; }

    /** A pack's name as the desk and its routes give it: the file's own name, or {@code <folder>.json} for a folder. */
    public static String fileName(Path pack) {
        String n = pack.getFileName().toString();
        return Files.isDirectory(pack) ? n + ".json" : n;
    }

    /** Whether a path is a pack folder (a folder with pack.json). */
    public static boolean isFolder(Path pack) { return Files.isRegularFile(pack.resolve(PACK)); }

    /** The packs (files and folders) in order of their names; what's wrong with the folder is added to problems. */
    public List<Path> listing(List<Object> problems) {
        List<Path> packs = new ArrayList<>();
        scan(root.get(), packs, problems);
        Path more = imported == null ? null : imported.get();
        if (more != null) {
            List<Path> extra = new ArrayList<>();
            scan(more, extra, problems);
            List<String> have = packs.stream().map(p -> PackDao.fileName(p).toLowerCase()).toList();
            for (Path p : extra) if (!have.contains(PackDao.fileName(p).toLowerCase())) packs.add(p);
        }
        List<String> folders = packs.stream().filter(Files::isDirectory).map(PackDao::fileName).toList();
        packs.removeIf(p -> {
            boolean shadowed = !Files.isDirectory(p) && folders.stream().anyMatch(f -> f.equalsIgnoreCase(p.getFileName().toString()));
            if (shadowed) problems.add("“" + p.getFileName() + "” is left out: the folder " + p.getFileName().toString().replaceFirst("(?i)\\.json$", "") + "/ is that pack");
            return shadowed;
        });
        packs.sort(Comparator.comparing(PackDao::fileName));
        return packs;
    }

    private static void scan(Path dir, List<Path> packs, List<Object> problems) {
        if (dir == null || !Files.isDirectory(dir)) return;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir)) {
            for (Path f : ds) {
                String n = f.getFileName().toString();
                if (n.startsWith(".")) continue;
                if (Files.isDirectory(f)) { if (isFolder(f)) packs.add(f); else problems.add("“" + n + "” is a folder without " + PACK + ": a pack is one .json file, or a folder with " + PACK); }
                else if (n.toLowerCase().endsWith(".json") && !n.toLowerCase().endsWith(".index.json")) packs.add(f);
            }
        } catch (IOException e) { problems.add("The shapes folder can't be read: " + e.getMessage()); }
    }

    /** Whether a pack of this name is there already (in either folder). */
    public boolean has(String name) {
        String want = name.toLowerCase().replaceFirst("\\.json$", "");
        return listing(new ArrayList<>()).stream().anyMatch(p -> PackDao.fileName(p).toLowerCase().replaceFirst("\\.json$", "").equals(want));
    }

    /** Keeps a pack brought in from Studio packs as one file in user-data/imported-shapes/ (never over a pack that is there). */
    public String saveImported(Map<String, Object> pack) throws IOException {
        if (imported == null) throw new IOException("there is nowhere to keep imported shapes");
        String name = Util.str(pack, "name").trim();
        String file = Util.slug(name, "shapes").toLowerCase().replaceAll("[^a-z0-9-]", "-");
        if (name.isEmpty() || file.isEmpty() || file.length() > 60) throw new IOException("the pack needs a plain name");
        if (has(file)) throw new IOException("There is already a shapes pack called “" + file + "”.");
        String text = Json.write(pack);
        if (text.length() > MAX_PACK) throw new IOException("the pack is too big");
        Files.createDirectories(imported.get());
        Files.writeString(imported.get().resolve(file + ".json"), text);
        pixelstudios.store.ChangedItems.noteList("readymades");   // saved around StoreFiles: the search compares the ready-made shapes
        return file + ".json";
    }

    /** The packs, in order (what can't be read is left for listing() to say). */
    public List<Path> packFiles() { return listing(new ArrayList<>()); }

    /** A pack's JSON, as one file holds it ({name, for, order, note, categories: [{name, viewBox, shapes}]}); for a folder,
     *  put together from its files: a shape that can't be read is left out and named in problems. IOException or
     *  RuntimeException when the pack itself (its file, or its pack.json) can't be read. */
    public Map<String, Object> read(Path pack, List<Object> problems) throws IOException {
        if (!Files.isDirectory(pack)) return readJson(pack, MAX_PACK);
        return readFolder(pack, null, problems);
    }

    /** As {@link #read}, but for a folder only the named category's shapes are read (the others are listed without shapes):
     *  a lookup by name reads one folder, not the whole pack. */
    public Map<String, Object> readCategory(Path pack, String category, List<Object> problems) throws IOException {
        if (!Files.isDirectory(pack)) return readJson(pack, MAX_PACK);
        return readFolder(pack, category, problems);
    }

    private Map<String, Object> readFolder(Path pack, String only, List<Object> problems) throws IOException {
        Map<String, Object> m = readJson(pack.resolve(PACK), MAX_SHAPE);
        String name = fileName(pack);
        List<Object> cats = new ArrayList<>();
        int count = 0;
        for (Map<String, Object> c : Util.maps(m.get("categories"))) {
            Map<String, Object> cat = Util.obj();
            cat.putAll(c);
            List<Object> shapes = new ArrayList<>();
            String folder = Util.str(c, "folder");
            boolean wanted = only == null || Util.str(c, "name").equalsIgnoreCase(only);
            if (wanted && !Util.list(c.get("shapes")).isEmpty()) shapes.addAll(Util.list(c.get("shapes")));   // shapes written in pack.json itself
            else if (wanted) {
                Path dir = folder.matches("[A-Za-z0-9][A-Za-z0-9 ._-]{0,80}") && !folder.contains("..") ? pack.resolve(folder) : null;
                if (dir == null || !Files.isDirectory(dir)) problems.add("“" + name + "” → " + Util.str(c, "name") + ": its folder “" + folder + "” isn't there");
                else {
                    List<Map<String, Object>> read = new ArrayList<>();
                    try (Stream<Path> fs = Files.list(dir)) {
                        for (Path f : fs.filter(p -> p.getFileName().toString().toLowerCase().endsWith(".json") && !p.getFileName().toString().startsWith(".")).sorted().toList()) {
                            if (++count > MOST_SHAPES) { problems.add("“" + name + "” has more than " + MOST_SHAPES + " shapes: the rest are left out"); break; }
                            try { Map<String, Object> s = readJson(f, MAX_SHAPE); s.putIfAbsent("order", 1000L); read.add(s); }
                            catch (IOException | RuntimeException e) { problems.add("“" + name + "” → " + Util.str(c, "name") + " → " + f.getFileName() + " can't be read (a shape is JSON with name and svg)"); }
                        }
                    }
                    read.sort(Comparator.comparingDouble(s -> s.get("order") instanceof Number n ? n.doubleValue() : 1000));
                    shapes.addAll(read);
                }
            }
            cat.remove("folder");
            cat.put("shapes", shapes);
            cats.add(cat);
        }
        m.put("categories", cats);
        return m;
    }

    private static Map<String, Object> readJson(Path f, long most) throws IOException {
        if (Files.size(f) > most) throw new IOException("too big");
        return Util.map(Json.parse(Files.readString(f)));
    }

    private Path indexFile(Path pack) {
        return pack.toAbsolutePath().getParent().resolve(fileName(pack).replaceFirst("(?i)\\.json$", "") + ".index.json");
    }

    /** When a pack last changed: its file's time, or the newest of a folder's files and folders. */
    private static FileTime changed(Path pack) throws IOException {
        if (!Files.isDirectory(pack)) return Files.getLastModifiedTime(pack);
        FileTime newest = Files.getLastModifiedTime(pack);
        try (Stream<Path> all = Files.walk(pack, 3)) {
            for (Path p : all.toList()) { FileTime t = Files.getLastModifiedTime(p); if (t.compareTo(newest) > 0) newest = t; }
        }
        return newest;
    }

    /** The pack's kept index when it is newer than the pack and reads as JSON, else null. */
    public Object keptIndex(Path pack) throws IOException {
        Path ix = indexFile(pack);
        if (Files.isRegularFile(ix) && Files.getLastModifiedTime(ix).compareTo(changed(pack)) >= 0) {
            try { return Json.parse(Files.readString(ix)); } catch (RuntimeException bad) { /* made again by the caller */ }
        }
        return null;
    }

    public void keepIndex(Path pack, Map<String, Object> index) {
        try { Files.writeString(indexFile(pack), Json.write(index)); } catch (IOException e) { /* a read-only folder: the index is still answered */ }
    }
}
