package pixelstudios.addons.autopilot.dao;

import pixelstudios.addons.AddOns;
import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Log;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Workflows' files (2026-12-19): workflows/wf-&lt;id&gt;.json (each workflow), workflows/deleted/ (deleted ones, kept),
 * workflows/runs/run-&lt;id&gt;.json (each run). The starter workflows ship with the add-on, in resources/workflows/: they
 * are read-only (built_in) and are copied to be changed.
 */
public final class WorkflowDao {
    private WorkflowDao() {}

    private static Path dir() { return AutopilotData.dir().resolve("workflows"); }

    public static boolean valid(String id) { return id != null && id.matches("wf-[a-z0-9]{6}"); }
    public static boolean validRun(String id) { return id != null && id.matches("run-[a-z0-9]{6}"); }

    /** A new id no file has. */
    public static String newId(String prefix) {
        String id;
        do id = prefix + "-" + Util.hex(3); while (Files.exists(prefix.equals("run") ? dir().resolve("runs").resolve(id + ".json") : dir().resolve(id + ".json")));
        return id;
    }

    /** A workflow: the owner's, or a starter one; null when there is none. */
    public static Map<String, Object> read(String id) {
        for (Map<String, Object> s : starters()) if (Util.str(s, Keys.ID).equals(id)) return s;
        if (!valid(id)) return null;
        Map<String, Object> w = AutopilotData.read("workflows/" + id + ".json");
        return w.isEmpty() ? null : w;
    }

    public static void write(Map<String, Object> w) { AutopilotData.write("workflows/" + Util.str(w, Keys.ID) + ".json", w, false); }

    /** Every workflow: the starters first, then the owner's. */
    public static List<Map<String, Object>> all() {
        List<Map<String, Object>> out = new ArrayList<>(starters());
        try {
            if (Files.isDirectory(dir())) try (var ds = Files.newDirectoryStream(dir(), "wf-*.json")) {
                for (Path f : ds) { Map<String, Object> w = AutopilotData.read("workflows/" + f.getFileName()); if (!w.isEmpty()) out.add(w); }
            }
        } catch (IOException e) { Log.warn("Auto-pilot workflows: " + e.getMessage()); }
        return out;
    }

    /** Deleting keeps the file, in workflows/deleted/. */
    public static void delete(String id) throws IOException {
        Path f = dir().resolve(id + ".json"), to = dir().resolve("deleted").resolve(id + ".json");
        Files.createDirectories(to.getParent());
        if (Files.exists(f)) Files.move(f, to, StandardCopyOption.REPLACE_EXISTING);
    }

    // ------------------------------------------------------------ runs
    public static Map<String, Object> run(String id) {
        if (!validRun(id)) return null;
        Map<String, Object> r = AutopilotData.read("workflows/runs/" + id + ".json");
        return r.isEmpty() ? null : r;
    }

    public static void writeRun(Map<String, Object> r) { AutopilotData.write("workflows/runs/" + Util.str(r, Keys.ID) + ".json", r, false, true); }

    /** Every run, newest first. */
    public static List<Map<String, Object>> runs() {
        List<Map<String, Object>> out = new ArrayList<>();
        Path d = dir().resolve("runs");
        try {
            if (Files.isDirectory(d)) try (var ds = Files.newDirectoryStream(d, "run-*.json")) {
                for (Path f : ds) { Map<String, Object> r = AutopilotData.read("workflows/runs/" + f.getFileName()); if (!r.isEmpty()) out.add(r); }
            }
        } catch (IOException e) { Log.warn("Auto-pilot workflow runs: " + e.getMessage()); }
        out.sort((a, b) -> Util.str(b, AutopilotKeys.STARTED).compareTo(Util.str(a, AutopilotKeys.STARTED)));
        return out;
    }

    // ------------------------------------------------------------ starters (shipped with the add-on)
    private static volatile List<Map<String, Object>> starters;

    /** The starter workflows (resources/workflows/*.json), read once, each marked built_in. */
    public static List<Map<String, Object>> starters() {
        List<Map<String, Object>> s = starters;
        if (s != null) return copies(s);
        List<Map<String, Object>> out = new ArrayList<>();
        Path d = AddOns.folder("agent-autopilot").resolve("resources").resolve("workflows");
        try {
            if (Files.isDirectory(d)) try (var ds = Files.newDirectoryStream(d, "*.json")) {
                for (Path f : ds) {
                    try {
                        Map<String, Object> w = Util.map(Json.parse(Files.readString(f)));
                        w.put(AutopilotKeys.BUILT_IN, true);
                        if (Util.str(w, Keys.ID).matches("wf-[a-z0-9-]{3,40}")) out.add(w);
                    } catch (RuntimeException e) { Log.warn("Auto-pilot: starter workflow " + f.getFileName() + " can't be read: " + e.getMessage()); }
                }
            }
        } catch (IOException e) { Log.warn("Auto-pilot starter workflows: " + e.getMessage()); }
        out.sort((a, b) -> Util.str(a, Keys.NAME).compareTo(Util.str(b, Keys.NAME)));
        starters = out;
        return copies(out);
    }

    /** Deep copies, so a caller can't change the starters kept in memory. */
    private static List<Map<String, Object>> copies(List<Map<String, Object>> in) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> w : in) out.add(new LinkedHashMap<>(Util.map(Json.parse(Json.write(w)))));
        return out;
    }
}
