package pixelstudios.ai;

import pixelstudios.ai.api.IdeaStore;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.StoreLoader;
import pixelstudios.store.dao.IdeaDao;
import pixelstudios.util.Keys;
import pixelstudios.util.StorageException;
import pixelstudios.util.Util;
import pixelstudios.util.Who;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * (2027-01-02) The ideas as JSON files, one per idea in user-data/work/ideas/ (as before), kept in memory once read. A save
 * writes the file with {@link StoreFiles#writeJson}, so its earlier versions, "wait for Save" and the page's updates work as
 * they did. Versions count up from 1 when the studio starts.
 */
public final class JsonIdeaStore implements IdeaStore {
    private record Kept(Map<String, Object> idea, long version) {}

    private final Map<String, Kept> ideas = new LinkedHashMap<>();

    @Override public synchronized List<Stored> all(Who who) {
        List<Stored> out = new ArrayList<>();
        for (Kept k : ideas.values()) out.add(out(k));
        return out;
    }

    @Override public synchronized Optional<Stored> one(Who who, String id) {
        Kept k = id == null ? null : ideas.get(id);
        return k == null ? Optional.empty() : Optional.of(out(k));
    }

    @Override public synchronized Stored add(Who who, Map<String, Object> idea) {
        String id = Util.str(idea, Keys.ID);
        if (id.isEmpty()) throw new StorageException("An idea needs its id.");
        if (ideas.containsKey(id)) throw new StorageException.Changed("There is already an idea " + id + ".");
        return keep(id, idea, 1);
    }

    @Override public synchronized Stored save(Who who, Map<String, Object> idea, long version) {
        String id = Util.str(idea, Keys.ID);
        Kept now = ideas.get(id);
        if (now == null) throw new StorageException("That idea is gone.");
        if (now.version() != version) throw new StorageException.Changed("That idea changed meanwhile: open it again and make your change once more.");
        return keep(id, idea, version + 1);
    }

    @Override public synchronized void remove(Who who, String id) { ideas.remove(id); }

    @Override public synchronized void reread(String id) {
        if (id == null) {
            ideas.clear();
            StoreLoader.loadDir(IdeaDao.dir(), (k, v) -> ideas.put(k, new Kept(v, 1)));
        } else {
            Kept before = ideas.get(id);
            StoreLoader.loadFile(IdeaDao.file(id), Keys.ID, (k, v) -> ideas.put(k, new Kept(v, before == null ? 1 : before.version() + 1)));
        }
    }

    private Stored keep(String id, Map<String, Object> idea, long version) {
        Map<String, Object> mine = Util.map(copy(idea));
        try {
            StoreFiles.writeJson(IdeaDao.file(id), mine);
        } catch (UncheckedIOException e) {
            throw new StorageException("The idea couldn't be saved: " + e.getCause().getMessage(), e);
        }
        Kept k = new Kept(mine, version);
        ideas.put(id, k);
        return out(k);
    }

    private static Stored out(Kept k) { return new Stored(Util.map(copy(k.idea())), k.version()); }

    /** A deep copy of JSON values: maps and lists are new, the rest is kept (strings, numbers and booleans don't change). */
    static Object copy(Object v) {
        if (v instanceof Map<?, ?> m) {
            Map<String, Object> out = new LinkedHashMap<>();
            m.forEach((k, x) -> out.put(String.valueOf(k), copy(x)));
            return out;
        }
        if (v instanceof List<?> l) {
            List<Object> out = new ArrayList<>(l.size());
            for (Object x : l) out.add(copy(x));
            return out;
        }
        return v;
    }
}
