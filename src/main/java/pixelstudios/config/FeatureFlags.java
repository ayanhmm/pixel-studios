package pixelstudios.config;

import pixelstudios.util.Json;
import pixelstudios.util.Log;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Feature flags (2026-12-21, owner): which add-ons, and which features inside them (the add-ons in a "user-accessible-…" folder),
 * the person using this studio has on. Two places decide:
 * <ul>
 * <li>{@code configs/features/feature-flags.json} ({@code "addons": {"<id>": true or false}}), shipped, and replaced whole by
 * {@code user-data/configs/features/feature-flags.json}: an add-on marked false is off for good here, its switch can't be turned
 * on. An add-on the file doesn't name is allowed (so a new add-on works without editing it, as before this file existed).</li>
 * <li>The person's own switches in Site Settings → Feature flags, kept in {@code user-data/settings/feature-flags.json}
 * ({@code {"off": ["<id>", …]}}).</li>
 * </ul>
 * An add-on is on when no id in its chain (its outer add-ons, then its own) is marked false or switched off. Like server.json's
 * "addons" lists ({@link AddOnSwitches}), this is applied where the add-on folders are collected at start ({@link AddOnFolders}),
 * so an add-on that is off behaves exactly as if its folder were missing (its entry points show the contact-admin box). A switch
 * changed while the studio runs is saved at once and applies when the studio next starts.
 * <p>
 * Built-in features (2026-12-24, owner): parts of the studio's own code that the administrator decides on the same way, in the
 * same file's {@code "features": {"<id>": true or false}} ({@link #BUILT_IN} lists them; today only Developer tools). Unlike an
 * add-on, a built-in feature the file doesn't name is off (big features are opt-in), so a user-data copy of the file from
 * before this section existed keeps it off. When the file says true, the person can still switch it off for themselves (the
 * same "off" list, applied at the next start).
 */
public final class FeatureFlags {
    /** Nothing marked and nothing switched off: every add-on on. */
    public static final FeatureFlags NONE = new FeatureFlags(Map.of(), Set.of());
    /** The shipped file's place under a configs folder. */
    public static final String FILE = "features/feature-flags.json";
    /** (2026-12-24) The built-in features the file can turn on, id → name, each off unless the file says true. */
    public static final Map<String, String> BUILT_IN = Map.of("developer-tools", "Developer tools");

    private final Map<String, Boolean> listed;
    private final Set<String> userOff;
    private final Map<String, Boolean> features;

    public FeatureFlags(Map<String, Boolean> listed, Set<String> userOff) { this(listed, userOff, Map.of()); }
    public FeatureFlags(Map<String, Boolean> listed, Set<String> userOff, Map<String, Boolean> features) {
        this.listed = Collections.unmodifiableMap(new LinkedHashMap<>(listed));
        this.userOff = Collections.unmodifiableSet(new LinkedHashSet<>(userOff));
        this.features = Collections.unmodifiableMap(new LinkedHashMap<>(features));
    }

    /** What feature-flags.json says of this add-on: true, false, or null when it doesn't name it. */
    public Boolean listed(String id) { return listed.get(id); }
    /** Every add-on the file names, as it names them. */
    public Map<String, Boolean> listedAll() { return listed; }
    /** The add-ons the person switched off. */
    public Set<String> userOff() { return userOff; }
    /** What the file's "features" section says, as it says it. */
    public Map<String, Boolean> featuresAll() { return features; }

    /** Whether the file keeps a built-in feature off for good: marked false, or not named (built-in features are opt-in). */
    public boolean featureLocked(String id) { return !Boolean.TRUE.equals(features.get(id)); }
    /** Whether a built-in feature is on: the file says true and the person didn't switch it off. */
    public boolean featureOn(String id) { return !featureLocked(id) && !userOff.contains(id); }

    /** Whether the add-on with this chain of ids (outermost first, its own last) is on. */
    public boolean on(List<String> chain) {
        for (String id : chain) if (Boolean.FALSE.equals(listed.get(id)) || userOff.contains(id)) return false;
        return true;
    }
    /** Whether the file keeps this add-on (or one it sits inside) off for good. */
    public boolean locked(List<String> chain) {
        for (String id : chain) if (Boolean.FALSE.equals(listed.get(id))) return true;
        return false;
    }

    /** These flags with the person's switch for one add-on changed. */
    public FeatureFlags withUser(String id, boolean on) {
        Set<String> off = new LinkedHashSet<>(userOff);
        if (on) off.remove(id); else off.add(id);
        return new FeatureFlags(listed, off, features);
    }

    /** The file's flags (the user-data copy over the shipped one) and the person's switches in this data folder. A file that
     *  isn't right stops the start with its name and field, like every config file. */
    static FeatureFlags read(ConfigFolder core, Path data) {
        Map<String, Boolean> listed = new LinkedHashMap<>(), features = new LinkedHashMap<>();
        Path file = core.file(FILE);
        if (file != null) {
            ConfigObject o = ConfigObject.of(ConfigFolder.read(file), ConfigFolder.name(file));
            o.only(List.of("addons", "features", "about"));
            ConfigObject a = o.object("addons");
            if (a != null) for (Map.Entry<String, Object> e : a.map().entrySet()) {
                String bad = AddOnSwitches.error(e.getKey());
                if (bad != null || e.getKey().contains("*")) throw a.bad(e.getKey(), "must be an add-on id (lower-case letters, digits and -)");
                if (!(e.getValue() instanceof Boolean b)) throw a.bad(e.getKey(), "must be true or false");
                listed.put(e.getKey(), b);
            }
            ConfigObject f = o.object("features");   // (2026-12-24) optional: a file from before has none, so every built-in feature is off
            if (f != null) for (Map.Entry<String, Object> e : f.map().entrySet()) {
                if (!BUILT_IN.containsKey(e.getKey())) throw f.bad(e.getKey(), "isn't a built-in feature (known: " + String.join(", ", BUILT_IN.keySet()) + ")");
                if (!(e.getValue() instanceof Boolean b)) throw f.bad(e.getKey(), "must be true or false");
                features.put(e.getKey(), b);
            }
        }
        return new FeatureFlags(listed, data == null ? Set.of() : readUser(data), features);
    }

    /** Where the person's switches are kept. */
    public static Path userFile(Path data) { return data.resolve("settings").resolve("feature-flags.json"); }

    /** The add-ons the person switched off; none when the file is missing (a file that can't be read is warned about and
     *  counts as none, so the studio still starts with everything on). */
    public static Set<String> readUser(Path data) {
        Path f = userFile(data);
        Set<String> out = new LinkedHashSet<>();
        if (!Files.isRegularFile(f)) return out;
        try {
            for (Object x : Util.list(Util.map(Json.parse(Files.readString(f))).get("off")))
                if (x != null && AddOnSwitches.error(x.toString()) == null && !x.toString().contains("*")) out.add(x.toString());
        } catch (IOException | RuntimeException e) {
            Log.warn("Feature flags: " + f.getFileName() + " can't be read, so every add-on is on: " + e.getMessage());
        }
        return out;
    }

    /** Saves the person's switches (written to a new file, then moved over the old one). */
    public static void saveUser(Path data, Set<String> off) throws IOException {
        Path f = userFile(data);
        Files.createDirectories(f.getParent());
        Path tmp = f.resolveSibling(".feature-flags.json.tmp");
        Files.writeString(tmp, Json.pretty(Util.obj("off", new ArrayList<>(off))));
        Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
}
