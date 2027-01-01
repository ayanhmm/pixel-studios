package pixelstudios.addons.autopilot.mcp.dao;

import pixelstudios.util.PrivateFile;
import pixelstudios.addons.AddOns;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.Log;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The MCP server's own data (2026-12-24, the owner: "its own data in a user-data folder"): settings.json (on, port, the
 * tool groups it offers) and calls.json (a short log of the calls AI assistants made: when, which tool, whether it
 * worked, never its arguments). Nothing of Auto-pilot's own data is written here, and nothing here is a secret.
 */
public final class McpData {
    private McpData() {}

    /** The add-on's id, as its addon.json says. */
    public static final String ID = "autopilot-mcp-server";
    /** The port it listens on until the owner picks another (the studio's own is 8765). */
    public static final int DEFAULT_PORT = 8766;
    /** How many calls the log keeps (the oldest go first). */
    public static final int LOG_SIZE = 200;
    /** The groups it offers once it is on, until the owner picks others: reading, then editing (2026-12-24, the owner). */
    public static final List<String> READ_GROUPS = List.of("reading", "guides", "pictures", "look3d");
    public static final List<String> EDIT_GROUPS = List.of("drafting", "creating", "scenes", "images", "templates", "movements", "sounds", "watermarks", "ideas", "reviews", "props3d", "characters3d", "blocky", "testing");   // (2026-12-26, owner: "yes, add them") the 3D ones

    /** (2027-01-01, the owner: "Keep it as its own group in the MCP settings, off until he ticks it") building videos: never ticked by itself. */
    public static final List<String> BUILD_GROUPS = List.of("building");

    private static final Object LOCK = new Object();
    private static final String ON = "on", PORT = "port", GROUPS = "groups", CALLS = "calls";

    /** Its folder: the test's (PIXEL_STUDIOS_AUTOPILOT_DATA/mcp-server), its own user-data for the real studio, else the scratch studio's data. */
    public static Path dir() {
        String env = System.getenv("PIXEL_STUDIOS_AUTOPILOT_DATA");
        if (env != null && !env.isBlank()) return Path.of(env).resolve("mcp-server");
        Path real = Config.app().resolve("user-data").toAbsolutePath().normalize();
        if (Config.ud().toAbsolutePath().normalize().equals(real)) return AddOns.folder(ID).resolve("user-data");
        return Config.ud().resolve(ID);
    }

    /** {on, port, groups}: off, on 8766, the read and edit groups, until the owner changes them. */
    public static Map<String, Object> settings() {
        Map<String, Object> s = read("settings.json");
        if (!(s.get(ON) instanceof Boolean)) s.put(ON, false);
        long port = (long) Util.num(s, PORT);
        if (port < 1024 || port > 65535) s.put(PORT, (long) DEFAULT_PORT);
        if (!(s.get(GROUPS) instanceof List<?>)) {
            List<Object> g = new ArrayList<>(READ_GROUPS);
            g.addAll(EDIT_GROUPS);
            s.put(GROUPS, g);
        }
        return s;
    }

    public static boolean on(Map<String, Object> s) { return Util.truthy(s, ON); }
    public static int port(Map<String, Object> s) { return (int) Util.num(s, PORT); }
    public static List<String> groups(Map<String, Object> s) { return Util.list(s.get(GROUPS)).stream().map(String::valueOf).toList(); }

    /** Saves what changed: on, port (1024–65535, not the studio's own), groups. Answers what's wrong, or null. */
    public static String save(Map<String, Object> change) {
        synchronized (LOCK) {
            Map<String, Object> s = settings();
            if (change.get(ON) instanceof Boolean b) s.put(ON, b);
            if (change.containsKey(PORT)) {
                long p = (long) Util.num(change, PORT);
                if (p < 1024 || p > 65535) return "Pick a port from 1024 to 65535.";
                if (p == Config.port()) return "That's the studio's own port; pick another.";
                s.put(PORT, p);
            }
            if (change.get(GROUPS) instanceof List<?> g) s.put(GROUPS, new ArrayList<>(g.stream().map(String::valueOf).distinct().toList()));
            write("settings.json", s);
            return null;
        }
    }

    /** One call to the log: tool, whether it worked, how long it took, a short note (never the arguments). */
    public static void log(String session, String tool, boolean ok, long ms, String note) {
        synchronized (LOCK) {
            List<Object> calls = new ArrayList<>(Util.list(read("calls.json").get(CALLS)));
            calls.add(Util.obj("at", Util.stamp(), "session", Util.cut(session, 12), "tool", tool, "ok", ok, "ms", ms, "note", Util.cut(note, 160)));
            while (calls.size() > LOG_SIZE) calls.remove(0);
            try { write("calls.json", Util.obj(CALLS, calls)); }
            catch (RuntimeException e) { Log.warn("MCP server: the call log can't be written: " + e.getMessage()); }
        }
    }

    /** The newest calls first. */
    public static List<Map<String, Object>> calls(int most) {
        List<Map<String, Object>> all = new ArrayList<>(Util.maps(read("calls.json").get(CALLS)));
        java.util.Collections.reverse(all);
        return all.subList(0, Math.min(most, all.size()));
    }

    public static void clearLog() { synchronized (LOCK) { write("calls.json", Util.obj(CALLS, new ArrayList<>())); } }

    private static Map<String, Object> read(String name) {
        Path p = dir().resolve(name);
        if (!Files.isRegularFile(p)) return new LinkedHashMap<>();
        try { return Util.map(Json.parse(Files.readString(p))); }
        catch (IOException | RuntimeException e) { Log.warn("MCP server: " + name + " can't be read: " + e.getMessage()); return new LinkedHashMap<>(); }
    }

    private static void write(String name, Map<String, Object> obj) {
        Path p = dir().resolve(name);
        try {
            Files.createDirectories(p.getParent());
            Path tmp = p.resolveSibling(name + ".tmp-" + Util.hex(3));
            Files.writeString(tmp, Json.pretty(obj));
            PrivateFile.replace(tmp, p);
        } catch (IOException e) { throw new java.io.UncheckedIOException(e); }
    }
}
