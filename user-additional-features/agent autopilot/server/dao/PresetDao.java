package pixelstudios.addons.autopilot.dao;

import pixelstudios.addons.AddOns;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** The add-on's settings.txt, where the providers offered are listed. */
public final class PresetDao {
    private PresetDao() {}

    /** Its lines; none when there is no such file. */
    public static List<String> lines() throws IOException {
        Path f = AddOns.folder("agent-autopilot").resolve("settings.txt");
        return Files.isRegularFile(f) ? Files.readAllLines(f) : List.of();
    }
}
