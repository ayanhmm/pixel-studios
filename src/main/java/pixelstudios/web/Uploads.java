package pixelstudios.web;

import pixelstudios.util.Log;
import pixelstudios.config.Config;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Where files being uploaded are written while they arrive. */
public final class Uploads {
    private Uploads() {}

    /** Where an upload is written while it arrives: downloads/, or for one tool on its own (Config.toolName()) media/.uploads/
     *  (2026-12-03: its user-data/ keeps only what it uses). */
    static Path dir() { return Config.tool() ? Config.ud().resolve("media").resolve(".uploads") : Config.ud().resolve("downloads"); }

    /** (code review 2026-12-02 #33) upload parts left when the studio stopped mid-upload: unfinished copies, never a whole file. */
    public static void dropStale() {
        Path dir = dir();
        if (!Files.isDirectory(dir)) return;
        try (var ds = Files.newDirectoryStream(dir, ".incoming-*.part")) {
            for (Path p : ds) Files.deleteIfExists(p);
        } catch (IOException e) { Log.warn("Couldn't tidy unfinished uploads: " + e.getMessage()); }
    }
}
