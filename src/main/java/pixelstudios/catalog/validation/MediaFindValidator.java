package pixelstudios.catalog.validation;

import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.catalog.api.MediaFind;
import pixelstudios.util.Keys;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * (2026-12-28) Reads a paged search of pictures or sounds (GET /api/images/find?q=&tags=a,b&kind=&ids=a,b&sort=&first=
 * &hidden=1&page=&per=&fields=ids, or the same as a POST body, where tags and ids may be lists). Each value is checked;
 * a page's size is at most {@link MediaFind#MOST} ({@link MediaFind#MOST_IDS} with fields=ids).
 */
public final class MediaFindValidator {
    private MediaFindValidator() {}

    /** The longest search words, tag and id. */
    static final int MAX_WORDS = 300, MAX_TAG = 40, MAX_TAGS = 12, MAX_ID = 80;
    private static final List<String> IMAGE_KINDS = List.of("picture", "svg", "lottie", "3d", "surface", "scene3d", "flat"), AUDIO_KINDS = List.of("music", "voice", "effect");
    private static final List<String> SORTS = List.of("", "name", "newest", "oldest"), AUDIO_SORTS = List.of("short", "long");

    /** What was asked, checked, or {error}. */
    public record Read(MediaFind find, String error) {
        static Read bad(String e) { return new Read(null, e); }
    }

    /** list: images or audio; in: the query or the body. */
    public static Read read(String list, Map<String, Object> in) {
        if (!List.of("images", "audio").contains(list)) return Read.bad("Search images or audio.");
        for (String k : List.of(Keys.Q, Keys.KIND, CatalogKeys.SORT, Keys.FIRST, CatalogKeys.FIELDS))
            if (text(in.get(k)).equals(NOT_TEXT)) return Read.bad(k + " is text.");
        String words = text(in.get(Keys.Q));
        if (words.length() > MAX_WORDS) return Read.bad("q is at most " + MAX_WORDS + " characters.");
        List<String> tags = names(in.get(Keys.TAGS));
        if (tags == null || tags.size() > MAX_TAGS || tags.stream().anyMatch(t -> t.length() > MAX_TAG)) return Read.bad("tags are at most " + MAX_TAGS + ", each at most " + MAX_TAG + " characters.");
        tags.replaceAll(t -> t.toLowerCase(Locale.ROOT));
        String kind = text(in.get(Keys.KIND)).toLowerCase(Locale.ROOT);
        List<String> kinds = list.equals("audio") ? AUDIO_KINDS : IMAGE_KINDS;
        if (!kind.isEmpty() && !kinds.containsAll(List.of(kind.split(",", -1)))) return Read.bad("kind is " + String.join(", ", kinds) + ", or several with commas (or left out: any).");
        List<String> ids = in.containsKey(Keys.IDS) ? names(in.get(Keys.IDS)) : null;
        if (in.containsKey(Keys.IDS) && (ids == null || ids.size() > MediaFind.MOST_ONLY || ids.stream().anyMatch(i -> i.length() > MAX_ID)))
            return Read.bad("ids are at most " + MediaFind.MOST_ONLY + " ids.");
        String sort = text(in.get(CatalogKeys.SORT)).toLowerCase(Locale.ROOT);
        if (!SORTS.contains(sort) && !(list.equals("audio") && AUDIO_SORTS.contains(sort)))
            return Read.bad("sort is name, newest or oldest" + (list.equals("audio") ? ", short or long" : "") + " (or left out: as the list is kept).");
        String first = text(in.get(Keys.FIRST)).toLowerCase(Locale.ROOT);
        if (first.length() > MAX_TAG) return Read.bad("first is a tag of at most " + MAX_TAG + " characters.");
        String fields = text(in.get(CatalogKeys.FIELDS));
        if (!List.of("", "ids").contains(fields)) return Read.bad("fields is ids (or left out: each item whole).");
        boolean idsOnly = fields.equals("ids");
        Integer page = whole(in.get(CatalogKeys.PAGE), 1), per = whole(in.get(CatalogKeys.PER), MediaFind.PER);
        if (page == null || page < 1 || page > 100_000) return Read.bad("page is a whole number from 1.");
        int most = idsOnly ? MediaFind.MOST_IDS : MediaFind.MOST;
        if (per == null || per < 1 || per > most) return Read.bad("per is a whole number from 1 to " + most + ".");
        return new Read(new MediaFind(list, words, tags, kind, ids, sort, first, yes(in.get(Keys.HIDDEN)), page, per, idsOnly), null);
    }

    /** What text() gives for a list or a map. */
    private static final String NOT_TEXT = "\u0000";

    private static String text(Object v) { return v == null ? "" : v instanceof String s ? s.strip() : v instanceof Number || v instanceof Boolean ? String.valueOf(v) : NOT_TEXT; }

    /** Names given as a list or as text with commas, blanks left out; null when they aren't names. */
    private static List<String> names(Object v) {
        List<String> out = new ArrayList<>();
        if (v == null) return out;
        List<?> parts = v instanceof String s ? List.of((Object[]) s.split(",")) : v instanceof List<?> l ? l : null;
        if (parts == null) return null;
        for (Object o : parts) {
            if (!(o instanceof String s)) return null;
            if (!s.isBlank() && !out.contains(s.strip())) out.add(s.strip());
        }
        return out;
    }

    private static Integer whole(Object v, int dflt) {
        if (v == null || "".equals(v)) return dflt;
        if (v instanceof Number n) return n.doubleValue() == Math.rint(n.doubleValue()) && Math.abs(n.doubleValue()) < 1e9 ? n.intValue() : null;
        try { return Integer.parseInt(String.valueOf(v).strip()); } catch (NumberFormatException e) { return null; }
    }

    private static boolean yes(Object v) { return v instanceof Boolean b ? b : List.of("1", "true").contains(String.valueOf(v)); }
}
