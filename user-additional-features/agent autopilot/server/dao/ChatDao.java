package pixelstudios.addons.autopilot.dao;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The chats' files: chats/&lt;id&gt;.json (each chat) and chats/deleted/ (deleted chats, kept). */
public final class ChatDao {
    private ChatDao() {}

    private static Path dir() { return AutopilotData.dir().resolve("chats"); }

    public static Path file(String id) { return dir().resolve(id + ".json"); }

    /** A chat's file by its name (ch-….json); empty when it isn't there or can't be read. */
    public static Map<String, Object> read(String fileName) { return AutopilotData.read("chats/" + fileName); }

    /** (2026-12-12) written compact, not pretty-printed: a chat holds every message and drawing, and is saved several times a step. */
    public static void write(String id, Map<String, Object> chat) { AutopilotData.write("chats/" + id + ".json", chat, false, true); }

    /** The names of the chat files there are. */
    public static List<String> fileNames() throws IOException {
        List<String> out = new ArrayList<>();
        if (!Files.isDirectory(dir())) return out;
        try (var ds = Files.newDirectoryStream(dir(), "ch-*.json")) {
            for (Path f : ds) out.add(f.getFileName().toString());
        }
        return out;
    }

    /** Deleting a chat keeps its file, in chats/deleted/. */
    public static void moveToDeleted(String id) throws IOException {
        Path f = file(id), to = dir().resolve("deleted").resolve(id + ".json");
        Files.createDirectories(to.getParent());
        if (Files.exists(f)) Files.move(f, to, StandardCopyOption.REPLACE_EXISTING);
    }
}
