package pixelstudios.config;

import java.util.List;
import java.util.Optional;

/**
 * (2027-01-01, the owner: "configs … behind a storage layer") Where config entries come from. The code asks this class for
 * an entry by name and never opens a file under configs/ itself, so a database can take the place of today's JSON files
 * ({@link JsonConfigSource}) without changing the code that reads them. See docs/creation-context/storage-plan-2027-01-01.md.
 *
 * <p>owner: {@link #STUDIO} for the studio's own configs, else an add-on's folder under user-additional-features/ (as
 * {@link Config#owner} gives it). A name is the entry's place under that owner's configs, without ".json".
 */
public interface ConfigSource {
    /** The studio's own configs. */
    String STUDIO = "";

    /** The entry that applies (an override over the shipped one), or empty when there is none. A value that isn't JSON
     *  throws {@link ConfigException}, naming where it is. */
    Optional<ConfigEntry> one(String owner, String name);

    /** Every entry under this kind (a folder: "sites", "lists"), at any depth, in name order. */
    List<ConfigEntry> all(String owner, String kind);

    /** (2027-01-02) Like {@link #all}, for a kind whose entries are each used on their own (the built-in cards): one that can't be
     *  read is left out and named in {@code problems}, and the others are still given. */
    default List<ConfigEntry> allReadable(String owner, String kind, List<String> problems) {
        try { return all(owner, kind); }
        catch (ConfigException e) { problems.add(e.getMessage()); return List.of(); }
    }
}
