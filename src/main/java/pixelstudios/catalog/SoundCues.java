package pixelstudios.catalog;

import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.config.Config;
import pixelstudios.store.StoreLoader;
import pixelstudios.util.Keys;
import pixelstudios.util.Log;
import pixelstudios.util.Util;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;

/**
 * (2027-01-02, the owner: "sound-triggers.json becomes a card kind, sound cues … Built-in cues can be copied, not edited. The
 * person's own go in user-data/catalog/sound-cues/ … A copy replaces its original. A change works without a restart.")
 * A sound cue: the words that suggest a kind of sound effect at a spoken word, {id, name, description, tags, volume (the level
 * offered, %), match (words a Library sound's name, other names or tags hold for it to fit), en, hi (the words said, in English
 * and in Hindi, in Devanagari and Roman letters)}. The studio's are files (configs/catalog/sound-cues/, read at start); the
 * person's own are in user-data/catalog/sound-cues/, each with CatalogKeys.REPLACES: the built-in one it was copied from, if any, which it
 * then stands in for. {@link SoundTriggers} uses the ones in use now.
 */
public final class SoundCues {
    private SoundCues() {}

    public static final String KIND = "sound-cues", BIN_KIND = "sound-cue";
    public static final int MAX_NAME = 40, MAX_WORDS = 300, MAX_MINE = 200, MAX_VOLUME = 100;
    /** What a cue of the person's has. */
    public static final List<String> FIELDS = List.of("id", "name", "description", "tags", "volume", "match", "en", "hi", "replaces");

    private static final Map<String, Map<String, Object>> own = new LinkedHashMap<>();
    /** The person's own, by id. */
    public static final Map<String, Map<String, Object>> MINE = Collections.unmodifiableMap(own);
    private static volatile int changes;

    public static Path dir() { return Config.ud().resolve("catalog").resolve(KIND); }
    public static void load() { own.clear(); StoreLoader.loadDir(dir(), "id", own, "the sound cues"); changes++; }
    public static void putMine(String id, Map<String, Object> cue) { own.put(id, cue); changes++; }
    public static void removeMine(String id) { own.remove(id); changes++; }
    /** Goes up with every change of the person's cues (the dictionary is made again then). */
    static int changes() { return changes; }

    private static volatile List<Map<String, Object>> readFrom, builtins = List.of();

    /** The studio's own, each checked as a person's is; a wrong one is named in the log and left out. */
    public static List<Map<String, Object>> builtins() {
        List<Map<String, Object>> cards = Config.builtinCards(KIND);
        if (cards != readFrom) {
            List<Map<String, Object>> ok = new ArrayList<>();
            for (Map<String, Object> c : cards) {
                Map<String, Object> plain = new LinkedHashMap<>(c);
                plain.remove(Keys.BUILTIN);
                String bad = error(plain);
                if (bad != null) Log.warn("Built-in cards: configs/catalog/sound-cues/" + Util.str(c, Keys.ID) + ".json: " + bad + "; left out");
                else ok.add(c);
            }
            builtins = List.copyOf(ok);
            readFrom = cards;
        }
        return builtins;
    }

    public static Map<String, Object> builtin(String id) {
        for (Map<String, Object> b : builtins()) if (Util.str(b, Keys.ID).equals(id)) return b;
        return null;
    }

    /** The cues in use: the person's own (by name), then the studio's that no copy of theirs replaces (in their order). */
    public static List<Map<String, Object>> inUse() {
        List<Map<String, Object>> out = new ArrayList<>();
        Set<String> replaced = new HashSet<>();
        List<Map<String, Object>> mine = new ArrayList<>(own.values());
        mine.sort(Comparator.comparing((Map<String, Object> m) -> Util.str(m, Keys.NAME).toLowerCase(Locale.ROOT)));
        for (Map<String, Object> m : mine) {
            Map<String, Object> o = new LinkedHashMap<>(m);
            o.put(Keys.BUILTIN, false);
            out.add(o);
            String r = Util.str(m, CatalogKeys.REPLACES);
            if (!r.isEmpty()) replaced.add(r);
        }
        for (Map<String, Object> b : builtins()) if (!replaced.contains(Util.str(b, Keys.ID))) out.add(b);
        return out;
    }

    /** What the trigger words are made from: the cues in use, as sound-triggers.json had them. */
    public static Map<String, Object> dictionary() { return Util.obj(CatalogKeys.CONCEPTS, inUse()); }

    // ------------------------------------------------------------ checks (each says why not, or null)
    public static String error(Map<String, Object> cue) {
        for (String k : cue.keySet()) if (!FIELDS.contains(k) && !List.of("created", "updated", "_v", "_at").contains(k)) return "a sound cue has a name, description, tags, level and words, not " + k;
        String name = Util.str(cue, Keys.NAME).strip();
        if (name.isEmpty() || name.length() > MAX_NAME) return "Give the sound cue a name of 1 to " + MAX_NAME + " characters.";
        if (cue.get(Keys.DESCRIPTION) != null && !(cue.get(Keys.DESCRIPTION) instanceof String s && s.length() <= MAX_WORDS)) return "The description is text of at most " + MAX_WORDS + " characters.";
        if (cue.containsKey(Keys.TAGS) && MediaDetails.tags(cue.get(Keys.TAGS)) == null) return MediaDetails.TAGS_ERROR;
        if (!(cue.get(Keys.VOLUME) instanceof Number v) || v.doubleValue() != Math.rint(v.doubleValue()) || v.intValue() < 1 || v.intValue() > MAX_VOLUME) return "The level is a whole number from 1 to " + MAX_VOLUME + " (%).";
        for (String k : List.of(CatalogKeys.MATCH, CatalogKeys.EN, CatalogKeys.HI)) if (SoundTriggers.triggers(cue.get(k)) == null) return SoundTriggers.ERROR;
        if (SoundTriggers.triggers(cue.get(CatalogKeys.EN)).isEmpty() && SoundTriggers.triggers(cue.get(CatalogKeys.HI)).isEmpty()) return "Give it at least one word that is said, in English or in Hindi.";
        return null;
    }
}
