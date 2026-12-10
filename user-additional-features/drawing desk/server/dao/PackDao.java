package pixelstudios.addons.drawingdesk.dao;

import pixelstudios.addons.AddOns;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** The packs' files in the add-on's folder user-readymade-shapes/: each pack, and the index kept beside it. */
public final class PackDao {
    private static final String SHAPES = "user-readymade-shapes";
    private static final long MAX_PACK = 20_000_000;

    private final Supplier<Path> root;

    /** The installed drawing desk's own shapes. */
    public PackDao() { this(() -> AddOns.folder("drawing-desk").resolve(SHAPES)); }

    /** The shapes in a given folder. */
    public PackDao(Supplier<Path> root) { this.root = root; }

    /** The files that are meant to be packs, in order; what's wrong with the folder is added to problems. */
    public List<Path> listing(List<Object> problems) {
        Path dir = root.get();
        List<Path> files = new ArrayList<>();
        if (Files.isDirectory(dir))
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir)) {
                for (Path f : ds) {
                    String n = f.getFileName().toString();
                    if (n.startsWith(".")) continue;
                    if (Files.isDirectory(f)) problems.add("“" + n + "” is a folder: a pack is one .json file");
                    else if (n.toLowerCase().endsWith(".json") && !n.toLowerCase().endsWith(".index.json")) files.add(f);
                }
            } catch (IOException e) { problems.add("The shapes folder can't be read: " + e.getMessage()); }
        files.sort(null);
        return files;
    }

    /** A pack file's JSON; an IOException or RuntimeException when it can't be read. */
    public Map<String, Object> read(Path f) throws IOException {
        if (Files.size(f) > MAX_PACK) throw new IOException("too big");
        return U.map(Json.parse(Files.readString(f)));
    }

    /** The pack files, in order. */
    public List<Path> packFiles() throws IOException {
        Path dir = root.get();
        List<Path> files = new ArrayList<>();
        if (!Files.isDirectory(dir)) return files;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir)) {
            for (Path f : ds) { String n = f.getFileName().toString().toLowerCase(); if (!n.startsWith(".") && Files.isRegularFile(f) && n.endsWith(".json") && !n.endsWith(".index.json")) files.add(f); }
        }
        files.sort(null);
        return files;
    }

    private Path indexFile(Path pack) {
        return root.get().resolve(pack.getFileName().toString().replaceFirst("(?i)\\.json$", "") + ".index.json");
    }

    /** The pack's kept index when it is newer than the pack and reads as JSON, else null. */
    public Object keptIndex(Path pack) throws IOException {
        Path ix = indexFile(pack);
        if (Files.isRegularFile(ix) && Files.getLastModifiedTime(ix).compareTo(Files.getLastModifiedTime(pack)) >= 0) {
            try { return Json.parse(Files.readString(ix)); } catch (RuntimeException bad) { /* made again by the caller */ }
        }
        return null;
    }

    public void keepIndex(Path pack, Map<String, Object> index) {
        try { Files.writeString(indexFile(pack), Json.write(index)); } catch (IOException e) { /* a read-only folder: the index is still answered */ }
    }
}
