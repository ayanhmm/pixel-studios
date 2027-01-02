package pixelstudios.ai;

import pixelstudios.ai.api.IdeaStore;
import pixelstudios.util.Keys;
import pixelstudios.util.StorageException;
import pixelstudios.util.Util;
import pixelstudios.util.Who;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** (2027-01-02) Ideas kept in memory only, for the tests: the same rules as {@link JsonIdeaStore}, no files. */
final class MemoryIdeaStore implements IdeaStore {
    private final Map<String, Stored> ideas = new LinkedHashMap<>();

    @Override public List<Stored> all(Who who) {
        List<Stored> out = new ArrayList<>();
        for (Stored s : ideas.values()) out.add(copy(s));
        return out;
    }

    @Override public Optional<Stored> one(Who who, String id) { return Optional.ofNullable(ideas.get(id)).map(MemoryIdeaStore::copy); }

    @Override public Stored add(Who who, Map<String, Object> idea) {
        String id = Util.str(idea, Keys.ID);
        if (id.isEmpty()) throw new StorageException("An idea needs its id.");
        if (ideas.containsKey(id)) throw new StorageException.Changed("There is already an idea " + id + ".");
        ideas.put(id, copy(new Stored(idea, 1)));
        return one(who, id).orElseThrow();
    }

    @Override public Stored save(Who who, Map<String, Object> idea, long version) {
        String id = Util.str(idea, Keys.ID);
        Stored now = ideas.get(id);
        if (now == null) throw new StorageException("That idea is gone.");
        if (now.version() != version) throw new StorageException.Changed("That idea changed meanwhile.");
        ideas.put(id, copy(new Stored(idea, version + 1)));
        return one(who, id).orElseThrow();
    }

    @Override public void remove(Who who, String id) { ideas.remove(id); }

    @Override public void reread(String id) { /* nothing to read */ }

    private static Stored copy(Stored s) { return new Stored(Util.map(JsonIdeaStore.copy(s.idea())), s.version()); }
}
