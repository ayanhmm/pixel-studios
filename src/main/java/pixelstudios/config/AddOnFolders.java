package pixelstudios.config;

import pixelstudios.util.Log;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.util.Json;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.nio.file.Path;
import java.nio.file.Files;
import java.nio.file.DirectoryStream;
import java.io.IOException;

/** Where the installed add-ons are. */
public final class AddOnFolders {
    private AddOnFolders() {}

    /** Where they live (tests point it elsewhere: PIXEL_STUDIOS_ADDONS). */
    public static Path dir() {
        String env = System.getenv("PIXEL_STUDIOS_ADDONS");
        return env != null && !env.isBlank() ? Path.of(env) : Config.app().resolve("user-additional-features");
    }
    private static volatile AddOnSwitches switches = AddOnSwitches.ALL;

    /** Which add-ons this install turns off (server.json "addons", read by {@link Config#load}). */
    static void use(AddOnSwitches s) { switches = s == null ? AddOnSwitches.ALL : s; }

    /** This install's allow and deny lists (empty: every add-on on). */
    public static AddOnSwitches switches() { return switches; }

    private static volatile FeatureFlags flags = FeatureFlags.NONE;
    /** (2026-12-21) The feature flags as read at start (configs/features/feature-flags.json and the person's switches). */
    static void useFlags(FeatureFlags f) { flags = f == null ? FeatureFlags.NONE : f; }
    /** The feature flags this run started with (a switch changed since applies at the next start). */
    public static FeatureFlags flags() { return flags; }

    /** The folders that are add-ons, only in their proper places: directly in user-additional-features/ with an
     *  addon.json; or, where such an add-on names a folder of its own in "holds" (user-accessible-…), directly in that
     *  one (and so on down). A folder put anywhere else is ignored (run.sh builds by the same rule). An add-on this install
     *  turns off ({@link AddOnSwitches}), and everything inside it, is left out here, as if its folder were missing. */
    public static List<Path> folders() { return folders(dir(), switches, flagsAll()); }

    /** (2026-12-24, owner: "turning them on and off should make a feature appear or disappear") What the file allows, with none of
     *  the person's own switches: every add-on it allows is built when the studio starts, and the person's switches
     *  ({@link #flagsNow}) only decide which of them are on, so a switch can be moved while the studio runs. */
    public static FeatureFlags flagsAll() { return new FeatureFlags(flags.listedAll(), java.util.Set.of(), flags.featuresAll()); }

    /** The file's flags with the person's switches as they are now (read from user-data each time). */
    public static FeatureFlags flagsNow() { return new FeatureFlags(flags.listedAll(), FeatureFlags.readUser(Config.ud()), flags.featuresAll()); }

    /** The same for this add-ons folder and these switches (the tests use their own). */
    public static List<Path> folders(Path dir, AddOnSwitches sw) { return folders(dir, sw, FeatureFlags.NONE); }

    /** …and these feature flags: an add-on they turn off, and everything inside it, is left out too. */
    public static List<Path> folders(Path dir, AddOnSwitches sw, FeatureFlags ff) {
        List<Path> out = new ArrayList<>();
        for (Path f : inside(dir)) collect(f, 0, List.of(), sw, ff, null, out);
        out.sort(null);   // an outer folder before the ones inside it
        return out;
    }

    /** One add-on folder with its chain of ids (outer add-ons first, its own last) and its name. */
    public record Entry(Path folder, List<String> chain, String name) {
        public String id() { return chain.get(chain.size() - 1); }
    }
    /** Every add-on folder in its proper place, on or off (Site Settings → Feature flags lists them), outer ones first. */
    public static List<Entry> every(Path dir) {
        List<Entry> out = new ArrayList<>();
        for (Path f : inside(dir)) collect(f, 0, List.of(), AddOnSwitches.ALL, FeatureFlags.NONE, out, new ArrayList<>());
        out.sort(java.util.Comparator.comparing(e -> e.folder().toString()));
        return out;
    }
    private static void collect(Path f, int depth, List<String> outer, AddOnSwitches sw, FeatureFlags ff, List<Entry> entries, List<Path> out) {
        if (depth > 4 || !Files.isRegularFile(f.resolve("addon.json"))) return;
        Map<String, Object> m;
        try { m = Util.map(Json.parse(Files.readString(f.resolve("addon.json")))); }
        catch (IOException | RuntimeException e) { out.add(f); return; }   // (load() says its addon.json can't be read)
        List<String> chain = new ArrayList<>(outer);
        chain.add(Util.str(m, Keys.ID));
        if (!sw.on(chain) || !ff.on(chain)) return;   // turned off here: as if the folder (and all inside it) weren't there
        out.add(f);
        if (entries != null) entries.add(new Entry(f, List.copyOf(chain), Util.truthy(m, Keys.NAME) ? Util.str(m, Keys.NAME) : chain.get(chain.size() - 1)));
        String holds = Util.str(m, Keys.HOLDS);
        if (holds.matches("user-accessible-[a-z-]{1,40}")) for (Path g : inside(f.resolve(holds))) collect(g, depth + 1, chain, sw, ff, entries, out);
    }
    private static List<Path> inside(Path d) {
        List<Path> out = new ArrayList<>();
        if (!Files.isDirectory(d)) return out;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(d)) { for (Path f : ds) if (Files.isDirectory(f)) out.add(f); }
        catch (IOException e) { Log.warn("Add-ons: " + e.getMessage()); }
        return out;
    }
}
