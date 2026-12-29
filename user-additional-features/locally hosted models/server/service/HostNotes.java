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
public final class HostNotes {
    private HostNotes() {}

    static String builtIn(Path folder) {
        if (folder == null || folder.getFileName() == null) return "";
        String own = read(folder);
        Path app = AddOns.folder("locally-hosted-models");
        return !own.isEmpty() || app == null ? own : read(app.resolve("user-accessible-models").resolve(folder.getFileName().toString()));
    }

    /** (2026-12-29) What a voice model does itself ("acting" in its pixel-host.json, else in the host of the same folder
     *  name that comes with the app), put on the entry as it's handed out; never saved with it. Nothing when it has none. */
    public static void addActing(Map<String, Object> e) {
        Path folder = LocalModels.folderOf(Util.str(e, pixelstudios.util.Keys.FOLDER));
        if (folder == null || folder.getFileName() == null) return;
        Object own = acting(folder);
        Path app = AddOns.folder("locally-hosted-models");
        Object a = own != null || app == null ? own : acting(app.resolve("user-accessible-models").resolve(folder.getFileName().toString()));
        if (a != null) e.put(pixelstudios.util.Keys.ACTING, a); else e.remove(pixelstudios.util.Keys.ACTING);
    }

    private static Object acting(Path folder) {
        Path f = folder.resolve("pixel-host.json");
        Map<String, Object> m = Files.isRegularFile(f) ? StoreFiles.readJson(f) : null;
        return m != null && m.get("acting") instanceof Map<?, ?> a ? Util.map(a) : null;
    }

    private static String read(Path folder) {
        Path f = folder.resolve("pixel-host.json");
        Map<String, Object> m = Files.isRegularFile(f) ? StoreFiles.readJson(f) : null;
        if (m == null) return "";
        List<Object> lines = Util.list(m.get("usage_notes"));
        return (lines.isEmpty() ? Util.str(m, "usage_notes") : String.join("\n", lines.stream().map(String::valueOf).toList())).strip();
    }
}
