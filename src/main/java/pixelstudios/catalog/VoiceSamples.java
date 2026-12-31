package pixelstudios.catalog;

import pixelstudios.config.Config;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.StoreLoader;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Catalog → Audio → Voice samples (2026-12-31, owner: "some sample voices with proper descriptions so that models like qwen base can be
 * assigned voices from here … while other models can get the description to create the voice … also allow assigning variants to these …
 * linked to the dialogue delivery cards"). A sample is a person's voice: a name, who speaks and how they sound in words, a short
 * recording (1 to 30 seconds, its own copy), and variants, the same person speaking in one dialogue delivery each.
 *
 * <p>A voice card names one in its {@code sample} ("vs-…"; any other id there is a Library sound, as before). A voice model that copies a
 * recording gets the variant of the line's delivery, else the main recording; one that makes a voice from words gets the description.
 * Kept in user-data/catalog/voice-samples/&lt;id&gt;.json, the recordings in its files/.
 */
public final class VoiceSamples {
    private VoiceSamples() {}

    public static final String PREFIX = "vs", BIN_KIND = "voice-sample";
    public static final int MAX_VARIANTS = 40, MAX_NAME = 60, MAX_WORDS = 300, MAX_SAID = 600;
    public static final double SHORTEST = 1, LONGEST = 30;

    private static final Map<String, Map<String, Object>> all = new LinkedHashMap<>();

    public static Path dir() { return Config.ud().resolve("catalog").resolve("voice-samples"); }
    public static Path files() { return dir().resolve("files"); }
    public static Path json(String id) { return dir().resolve(id + ".json"); }
    public static void load() { all.clear(); StoreLoader.loadDir(dir(), "id", all, "the voice samples"); }

    public static Map<String, Object> get(String id) { return all.get(id); }
    public static void put(String id, Map<String, Object> entry) { all.put(id, entry); }
    public static void remove(String id) { all.remove(id); }
    /** A voice card's sample is one of these, not a Library sound. */
    public static boolean names(String id) { return id.startsWith(PREFIX + "-"); }

    /** Every sample as the page gets it, each recording with its address, by name. */
    public static List<Object> list() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> x : all.values()) out.add(out(x));
        out.sort((a, b) -> Util.str(a, Keys.NAME).compareToIgnoreCase(Util.str(b, Keys.NAME)));
        return Collections.unmodifiableList(new ArrayList<Object>(out));
    }

    public static Map<String, Object> out(Map<String, Object> x) {
        Map<String, Object> o = withUrl(x);
        List<Object> variants = new ArrayList<>();
        for (Map<String, Object> v : variants(x)) variants.add(withUrl(v));
        o.put(Keys.VARIANTS, variants);
        return o;
    }
    private static Map<String, Object> withUrl(Map<String, Object> x) {
        Map<String, Object> o = new LinkedHashMap<>(x);
        o.put(Keys.URL, "user-data/" + Util.str(x, Keys.FILE));
        return o;
    }

    public static List<Map<String, Object>> variants(Map<String, Object> x) { return Util.maps(x.get(Keys.VARIANTS)); }

    /** The recording for a line said in this delivery: that variant's, else the main one. */
    public static Path recording(Map<String, Object> x, String delivery) {
        for (Map<String, Object> v : variants(x)) if (!delivery.isBlank() && Util.str(v, Keys.DELIVERY).equals(delivery)) return Bin.ud(Util.str(v, Keys.FILE));
        return Bin.ud(Util.str(x, Keys.FILE));
    }

    /** What a voice card says of its voice: its own description, else its sample's. */
    public static String described(Map<String, Object> card) {
        if (card == null) return "";
        String own = Util.str(card, Keys.DESCRIPTION);
        Map<String, Object> x = own.isBlank() ? get(Util.str(card, Keys.SAMPLE)) : null;
        return x == null ? own : Util.str(x, Keys.DESCRIPTION);
    }

    /** The projects and videos whose voice cards speak with it. */
    public static List<String> users(String id) {
        List<String> out = new ArrayList<>();
        for (Map<String, Object> p : Store.PROJECTS.values()) if (speaks(p, id)) out.add("project “" + Util.str(p, Keys.NAME) + "”");
        for (Map<String, Object> r : Store.REELS.values()) if (speaks(r, id)) out.add("video “" + Util.str(r, Keys.TITLE) + "”");
        return out;
    }
    private static boolean speaks(Map<String, Object> owner, String id) { return Util.maps(owner.get(Keys.VOICES)).stream().anyMatch(v -> Util.str(v, Keys.SAMPLE).equals(id)); }

    /** The samples with a variant in this delivery. */
    public static List<String> withDelivery(String name) {
        List<String> out = new ArrayList<>();
        for (Map<String, Object> x : all.values()) if (variants(x).stream().anyMatch(v -> Util.str(v, Keys.DELIVERY).equals(name))) out.add("voice sample “" + Util.str(x, Keys.NAME) + "”");
        return out;
    }
}
