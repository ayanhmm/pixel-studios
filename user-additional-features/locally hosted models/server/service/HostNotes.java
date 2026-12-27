package pixelstudios.addons.localmodels.service;

import pixelstudios.addons.AddOns;
import pixelstudios.store.StoreFiles;
import pixelstudios.util.Util;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * A model's built-in usage notes: "usage_notes" (a list of lines) in its folder's pixel-host.json, else in the host of
 * the same folder name that comes with the app, so a model set up before the notes existed has them too.
 */
final class HostNotes {
    private HostNotes() {}

    static String builtIn(Path folder) {
        if (folder == null || folder.getFileName() == null) return "";
        String own = read(folder);
        Path app = AddOns.folder("locally-hosted-models");
        return !own.isEmpty() || app == null ? own : read(app.resolve("user-accessible-models").resolve(folder.getFileName().toString()));
    }

    private static String read(Path folder) {
        Path f = folder.resolve("pixel-host.json");
        Map<String, Object> m = Files.isRegularFile(f) ? StoreFiles.readJson(f) : null;
        if (m == null) return "";
        List<Object> lines = Util.list(m.get("usage_notes"));
        return (lines.isEmpty() ? Util.str(m, "usage_notes") : String.join("\n", lines.stream().map(String::valueOf).toList())).strip();
    }
}
