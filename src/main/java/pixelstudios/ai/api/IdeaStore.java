package pixelstudios.ai.api;

import pixelstudios.util.Who;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * (2027-01-02, the storage layer) Where the Idea Board's ideas are kept. No file paths: the ideas' files are the store's
 * own (Recently deleted and backups still move them, through {@link IdeaFiles}). What it gives back is a copy, free to
 * change; only {@link #save} keeps a change. Each idea has a version, a counter kept in memory (saved files stay the same):
 * a save from an older version is refused. A store that can't be read or written throws
 * {@link pixelstudios.util.StorageException}. Called under Store.LOCK.
 */
public interface IdeaStore {
    static IdeaStore get() { return IdeaStoreHolder.instance; }

    static void use(IdeaStore store) { IdeaStoreHolder.instance = store; }

    /** One idea as it was given out: a copy, and the version it is. */
    record Stored(Map<String, Object> idea, long version) {}

    /** Every idea, in the order they were added. */
    List<Stored> all(Who who);

    Optional<Stored> one(Who who, String id);

    /** A new idea (it has its id). */
    Stored add(Who who, Map<String, Object> idea);

    /** Keeps this idea, given out at this version; refused (StorageException.Changed) when it changed meanwhile. */
    Stored save(Who who, Map<String, Object> idea, long version);

    /** Out of the store. Its file is left for Recently deleted to move. */
    void remove(Who who, String id);

    /** Reads an idea's file again (after Recently deleted put it back), or every idea when id is null (at start). */
    void reread(String id);
}

/** The one instance. Set once at start-up, before any thread that reads it. */
final class IdeaStoreHolder {
    private IdeaStoreHolder() {}

    static IdeaStore instance;
}
