package pixelstudios.config;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * (2027-01-01) Config entries from today's JSON files: the studio's {@code src/main/resources/configs/} and each add-on's
 * {@code resources/configs/}, with the overrides over each (user-data/configs/, an add-on's in
 * user-data/configs/addons/&lt;its folder&gt;/, then the tests' folder). A file at the same place in a later folder wins,
 * whole. Each call reads the file again, so an entry that is read every time (Auto-pilot's memory.json) still follows an
 * edit without a restart; the registry reads the rest once, at start.
 */
final class JsonConfigSource implements ConfigSource {
    private final Path shipped, addOns;
    private final List<Path> overrides;
    private final Map<String, ConfigFolder> folders = new ConcurrentHashMap<>();

    /** shipped: the studio's configs folder. overrides: the folders over it, the strongest last. addOns: where the add-on
     *  folders are (null: the studio's own configs only). */
    JsonConfigSource(Path shipped, List<Path> overrides, Path addOns) {
        this.shipped = shipped;
        this.overrides = List.copyOf(overrides);
        this.addOns = addOns;
    }

    /** The configs folder of this owner, with its overrides; null for an add-on that isn't there. */
    ConfigFolder folder(String owner) {
        if (owner == null) return null;
        if (owner.equals(STUDIO)) return folders.computeIfAbsent(STUDIO, k -> new ConfigFolder(layers(shipped, null)));
        if (addOns == null || !Config.safeOwner(owner)) return null;
        return folders.computeIfAbsent(owner, k -> new ConfigFolder(layers(addOns.resolve(owner).resolve("resources").resolve("configs"), Path.of(owner))));
    }

    private List<Path> layers(Path base, Path addOn) {
        List<Path> out = new ArrayList<>(List.of(base));
        for (Path o : overrides) out.add(addOn == null ? o : o.resolve("addons").resolve(addOn));
        return out;
    }

    @Override public Optional<ConfigEntry> one(String owner, String name) {
        ConfigFolder f = folder(owner);
        Path file = f == null ? null : f.file(name + ".json");
        return file == null ? Optional.empty() : Optional.of(new ConfigEntry(name, ConfigFolder.read(file), ConfigFolder.name(file)));
    }

    @Override public List<ConfigEntry> all(String owner, String kind) {
        ConfigFolder f = folder(owner);
        List<ConfigEntry> out = new ArrayList<>();
        if (f == null) return out;
        for (Map.Entry<String, Path> e : f.files(kind).entrySet())
            out.add(new ConfigEntry(e.getKey().substring(0, e.getKey().length() - ".json".length()), ConfigFolder.read(e.getValue()), ConfigFolder.name(e.getValue())));
        return out;
    }

    @Override public List<ConfigEntry> allReadable(String owner, String kind, List<String> problems) {
        ConfigFolder f = folder(owner);
        List<ConfigEntry> out = new ArrayList<>();
        if (f == null) return out;
        for (Map.Entry<String, Path> e : f.files(kind).entrySet()) {
            try { out.add(new ConfigEntry(e.getKey().substring(0, e.getKey().length() - ".json".length()), ConfigFolder.read(e.getValue()), ConfigFolder.name(e.getValue()))); }
            catch (ConfigException x) { problems.add(x.getMessage()); }
        }
        return out;
    }
}
