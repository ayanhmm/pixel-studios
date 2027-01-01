package pixelstudios.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/** (2027-01-02) Config entries kept in memory, for the tests: by owner ("" the studio, or an add-on's folder), then by name.
 *  The names are kept in the order the JSON files are listed in (their path with ".json"), so both load alike. */
final class MemoryConfigSource implements ConfigSource {
    private final Map<String, TreeMap<String, ConfigEntry>> entries = new LinkedHashMap<>();

    /** Every entry the other source has for these owners, as it is now. */
    static MemoryConfigSource copyOf(ConfigSource src, List<String> owners) {
        MemoryConfigSource m = new MemoryConfigSource();
        for (String owner : owners) for (ConfigEntry e : src.all(owner, "")) m.put(owner, e.name(), e.value());
        return m;
    }

    void put(String owner, String name, Object value) {
        entries.computeIfAbsent(owner, k -> new TreeMap<>()).put(name + ".json", new ConfigEntry(name, value, "memory:" + owner + "/" + name));
    }

    @Override public Optional<ConfigEntry> one(String owner, String name) {
        TreeMap<String, ConfigEntry> mine = entries.get(owner);
        return mine == null ? Optional.empty() : Optional.ofNullable(mine.get(name + ".json"));
    }

    @Override public List<ConfigEntry> all(String owner, String kind) {
        List<ConfigEntry> out = new ArrayList<>();
        TreeMap<String, ConfigEntry> mine = entries.get(owner);
        if (mine == null) return out;
        String start = kind.isEmpty() ? "" : kind + "/";
        for (ConfigEntry e : mine.values()) if (e.name().startsWith(start)) out.add(e);
        return out;
    }
}
