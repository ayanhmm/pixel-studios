package pixelstudios.catalog.validation;

import pixelstudios.catalog.SourceList;
import pixelstudios.util.Keys;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.store.Store;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * (2026-12-28, owner: refuse, "so agents dont make your mistake in future") What a script or an agent adds to the Catalog
 * needs a real name, description and tags. An agent had uploaded a film's pictures and sounds with file names for
 * descriptions and the same few tags on each, so nothing could be found again. The studio's own page isn't asked (it has
 * its Details section), nor are Auto-pilot's tools (AutopilotRouteTools checks them).
 */
public final class ItemDetailsValidator {
    private ItemDetailsValidator() {}

    static final int MIN_DESCRIPTION = 40, MIN_VARIANT_DESCRIPTION = 12, MIN_TAGS = 4, SAME_TAGS = 3;
    static final List<String> KINDS = List.of("character", "place", "thing");
    /** Tags that say where it came from or what kind of file it is: fine to give, but they find nothing, so they don't count. The
     *  online libraries' own tags (wikimedia commons, openverse…) count as these too: SourceList.libraryTags(), from sources.json. */
    static final Set<String> EMPTY_TAGS = Set.of("claude generated", "ai", "ai generated", "generated", "claude picked", "uploaded", "upload", "sfx", "sound", "effect", "audio", "music",
            "image", "picture", "video", "file", "test", "misc", "anything v3");
    static final String HOW = " These details are how a later video, made by someone who never saw this one, finds the item and knows when to use it. Look at (or listen to) this one item and write them for it: "
            + "name = what it is in general words, not a file name, a video's title or a scene number; "
            + "description = what it shows or sounds like, its look, light or feel, and which scenes it suits; "
            + "tags = who or what, setting, time of day, mood, style (for a picture, character, place or thing first); "
            + "aliases = other words someone would search for. "
            + "Don't fill them in from file names or give many items the same text, and don't put in filler to get past this check. "
            + "Send them with the upload (?name=&description=&tags=a,b&aliases=c,d, or in the JSON body). "
            + "The guide: agents/media.md, “Names, descriptions and tags”.";

    /** Why a request that doesn't come from the studio's page can't add (or change) an item, or null: fine, or not such a request. */
    public static String problem(String method, List<String> parts, Map<String, ?> sent) {
        if (!method.equals("POST") || parts.isEmpty() || !List.of("images", "audio", "videos").contains(parts.get(0))) return null;
        String kind = parts.get(0), last = parts.get(parts.size() - 1);
        boolean variant = kind.equals("images") && parts.size() >= 3 && parts.get(2).equals("variants") && (parts.size() == 3 || parts.size() == 4 && last.equals("upload"));
        boolean added = parts.size() == 2 && (last.equals("upload") || kind.equals("images") && last.equals("code"));
        if (!variant && !added) return parts.size() == 2 && !last.equals("tabs") ? emptied(sent) : null;
        List<String> bad = new ArrayList<>();
        String name = text(sent, Keys.NAME), description = text(sent, Keys.DESCRIPTION);
        if (name.isEmpty()) bad.add("it has no name");
        else if (fileName(name)) bad.add("“" + name + "” is a file name, not a name");
        describe(bad, name, description, variant ? MIN_VARIANT_DESCRIPTION : MIN_DESCRIPTION);
        List<Object> tags = MediaDetails.tags(sent.get(Keys.TAGS));
        if (tags == null) return MediaDetails.TAGS_ERROR;
        tag(bad, tags, kind, variant);
        if (bad.isEmpty() && !variant) copied(bad, kind, description, tags);
        return bad.isEmpty() ? null : "Not added: " + String.join("; ", bad) + "." + HOW;
    }

    /** A change that would take an item's description or tags away. */
    private static String emptied(Map<String, ?> sent) {
        List<String> bad = new ArrayList<>();
        if (sent.containsKey(Keys.DESCRIPTION)) describe(bad, text(sent, Keys.NAME), text(sent, Keys.DESCRIPTION), MIN_DESCRIPTION);
        List<Object> tags = MediaDetails.tags(sent.get(Keys.TAGS));
        if (sent.containsKey(Keys.TAGS) && tags != null && tags.isEmpty()) bad.add("it would be left with no tags");
        return bad.isEmpty() ? null : "Not changed: " + String.join("; ", bad) + "." + HOW;
    }

    private static void describe(List<String> bad, String name, String description, int least) {
        if (description.isEmpty()) bad.add("it has no description");
        else if (description.length() < least || !description.contains(" ")) bad.add("its description is too short to say what it is (at least " + least + " characters)");
        else if (!name.isEmpty() && plain(description).equals(plain(name))) bad.add("its description only repeats its name");
    }

    private static void tag(List<String> bad, List<Object> tags, String kind, boolean variant) {
        Set<String> library = SourceList.libraryTags();
        long real = tags.stream().filter(t -> !EMPTY_TAGS.contains(String.valueOf(t)) && !library.contains(String.valueOf(t))).count();
        int least = variant ? 1 : MIN_TAGS;
        if (tags.isEmpty()) bad.add("it has no tags");
        else if (real < least) bad.add("it needs at least " + least + " tag" + (least == 1 ? "" : "s") + " that say what it is (source and file-kind tags such as “claude generated” or “sfx” don't count)");
        if (!variant && kind.equals("images") && !tags.isEmpty() && !KINDS.contains(String.valueOf(tags.get(0)))) bad.add("a picture's first tag is character, place or thing");
    }

    /** The same text on many items is the sign that nobody looked at them. */
    private static void copied(List<String> bad, String kind, String description, List<Object> tags) {
        synchronized (Store.LOCK) {
            Map<String, Map<String, Object>> all = kind.equals("images") ? Store.IMAGES : kind.equals("audio") ? Store.AUDIO : Store.VIDEOS;
            Set<Object> mine = new HashSet<>(tags);
            int same = 0;
            for (Map<String, Object> e : all.values()) {
                if (plain(Util.str(e, Keys.DESCRIPTION)).equals(plain(description))) { bad.add("“" + Util.str(e, Keys.NAME) + "” already has this very description"); return; }
                if (mine.equals(new HashSet<>(Util.list(e.get(Keys.TAGS))))) same++;
            }
            if (same >= SAME_TAGS) bad.add(same + " other items already have exactly these tags, so they don't tell this one apart");
        }
    }

    /** IMG_1234, LSw_dl, scene3.png, picture-07: made for a folder, not for a person. */
    static boolean fileName(String name) {
        return name.matches("(?i).*\\.(png|jpe?g|webp|gif|svg|mp3|wav|m4a|ogg|flac|aac|mp4|mov|webm|m4v)") || !name.contains(" ") && name.matches(".*_.*|[A-Za-z]+-?\\d+");
    }

    private static String text(Map<String, ?> sent, String key) { return sent.get(key) == null ? "" : String.valueOf(sent.get(key)).strip(); }
    private static String plain(String s) { return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").strip(); }
}
