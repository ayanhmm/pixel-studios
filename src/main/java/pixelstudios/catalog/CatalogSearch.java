package pixelstudios.catalog;

import pixelstudios.addons.AddOns;
import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.store.Store;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.util.WordSearch;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * One search of the Catalog's pictures, sounds and videos (2026-12-13, owner): Catalog's search box and Auto-pilot's
 * Catalog search both ask here. By meaning when the semantic search add-on is installed and has an embedder (Connections →
 * AI agents → Semantic index); by words otherwise (every word must be there, "-word" or "not word" must not), with a
 * note saying why. What an item is read as ({@link #text}) starts with what kind of thing it is, so "rain" finds the
 * sound effect before a picture of rain when the words say "sound of rain".
 *
 * <p>(2026-12-17, owner) A {@link Filter} keeps only items whose accuracy ({@link Accuracy}) is at least a minimum, and
 * that have the wanted source tags ({@link Sources}). A picture's variants are part of what it reads as, and each result
 * carries its accuracy, its source tags, its variants and the variant that matches the words best.</p>
 */
public final class CatalogSearch {
    private CatalogSearch() {}

    /** The Catalog's lists a search can look in. */
    public static final List<String> KINDS = List.of("images", "audio", "videos");
    /** Most results one search gives. */
    public static final int MOST = 50;

    /** One item as a search reads it: its list, what kind of thing it is, its name, the text read, its own tags, and
     *  (2026-12-17) a copy of it, for filtering and for its variants. */
    public record Item(String id, String kind, String type, String name, String text, List<String> tags, Map<String, Object> item) {}

    /** (2026-12-17) Which items a search keeps: accuracy at least min (0 to 100; null: any) by the formula (blank: the
     *  average), unscored items dropped or kept, and every one of these source tags. */
    public record Filter(Double min, String formula, boolean dropUnscored, List<String> sources) {
        public static final Filter NONE = new Filter(null, "", false, List.of());
        boolean keeps(Item it) { return Accuracy.passes(it.item(), min, formula, dropUnscored) && Sources.hasAll(it.item(), sources); }
    }

    /** The items of these lists (all three when empty), hidden ones left out, as they are now. */
    public static List<Item> items(List<String> kinds) {
        List<String> ks = kinds == null || kinds.isEmpty() ? KINDS : kinds;
        List<Item> out = new ArrayList<>();
        synchronized (Store.LOCK) {
            for (String k : ks) {
                Map<String, Map<String, Object>> list = switch (k) { case "images" -> Store.IMAGES; case "audio" -> Store.AUDIO; case "videos" -> Store.VIDEOS; default -> Map.of(); };
                for (Map<String, Object> x : list.values()) {
                    if (Util.truthy(x, Keys.HIDDEN)) continue;
                    out.add(new Item(Util.str(x, Keys.ID), k, type(k, x), Util.str(x, Keys.NAME), text(k, x), tags(x), new LinkedHashMap<>(x)));
                }
            }
            // (2026-12-27) a 3D scene is kept as a picture and shown with the videos: looking in either list finds it, always as the picture it is
            if (ks.contains("videos") && !ks.contains("images")) for (Map<String, Object> x : Store.IMAGES.values())
                if (isScene(x) && !Util.truthy(x, Keys.HIDDEN)) out.add(new Item(Util.str(x, Keys.ID), "images", type("images", x), Util.str(x, Keys.NAME), text("images", x), tags(x), new LinkedHashMap<>(x)));
        }
        return out;
    }

    /** Whether a picture is a 3D scene (3D player: it carries a land, a cast and the camera's shots). */
    public static boolean isScene(Map<String, Object> x) { return x.get("scene3d") != null; }

    /** What kind of thing an item is, in plain words: picture, character, 3d model, drawing, animation; music, sound
     *  effect, voiceover; video; 3d scene. */
    public static String type(String kind, Map<String, Object> x) {
        if (kind.equals("audio")) return switch (Util.str(x, Keys.KIND)) { case "effect" -> "sound effect"; case "voice" -> "voiceover"; default -> "music"; };
        if (kind.equals("videos")) return "video";
        if (isScene(x)) return "3d scene";
        if (x.get(Keys.MODEL) != null) return "3d model";
        if (x.get(Keys.RIG) != null || tags(x).contains("character")) return "character";
        return switch (Util.str(x, Keys.KIND)) { case "svg" -> "drawing"; case "lottie" -> "animation"; default -> "picture"; };
    }

    /** What a search reads of an item: its kind first ("sound effect: rain on a tin roof. …"), then its name, description,
     *  other names and tags. Who made it isn't part of what it shows. */
    public static String text(String kind, Map<String, Object> x) {
        StringBuilder b = new StringBuilder(type(kind, x)).append(": ").append(Util.str(x, Keys.NAME).strip());
        String d = Util.str(x, Keys.DESCRIPTION).strip();
        if (!d.isEmpty()) b.append(". ").append(d);
        List<String> also = new ArrayList<>();
        for (Object a : Util.list(x.get(Keys.ALIASES))) if (!String.valueOf(a).isBlank()) also.add(String.valueOf(a).strip());
        if (!also.isEmpty()) b.append(". Also called: ").append(String.join(", ", also));
        List<String> t = tags(x);
        if (!t.isEmpty()) b.append(". Tags: ").append(String.join(", ", t));
        String v = variantText(x);   // (2026-12-17, owner) its variants are found too
        if (!v.isEmpty()) b.append(". Variants: ").append(v);
        return b.toString();
    }

    /** A picture's variants as a search reads them: "name (description; tags)", separated by "; " ("" when none). */
    public static String variantText(Map<String, Object> x) {
        List<String> out = new ArrayList<>();
        for (Map<String, Object> v : Variants.list(x)) {
            String d = Util.str(v, Keys.DESCRIPTION).strip();
            List<String> vt = tags(v);
            String more = (d.isEmpty() ? "" : d) + (vt.isEmpty() ? "" : (d.isEmpty() ? "" : "; ") + String.join(", ", vt));
            out.add(Util.str(v, Keys.NAME).strip() + (more.isEmpty() ? "" : " (" + more + ")"));
        }
        return String.join("; ", out);
    }

    static List<String> tags(Map<String, Object> x) {
        List<String> out = new ArrayList<>();
        for (Object t : Util.list(x.get(Keys.TAGS))) if (!String.valueOf(t).isBlank()) out.add(String.valueOf(t).strip().toLowerCase(Locale.ROOT));
        return out;
    }

    /**
     * A search. by: "meaning", "words", or "" (meaning when it can, else words). kinds: which lists ([] = all), tags: each
     * must be one of the item's own tags or its kind of thing. Answers {by, results: [{id, kind, type, name, score,
     * close?}], note?, meaning?: missing | no-embedder | not-indexed | failed}: score 0–1, best first; close marks a match by meaning
     * close enough to use as it is rather than make a near copy.
     */
    public static Map<String, Object> search(String q, List<String> kinds, List<String> tags, String by, int limit) {
        return search(q, kinds, tags, by, limit, Filter.NONE);
    }

    /** A search keeping only what the filter keeps (2026-12-17); its results carry accuracy, sources, variants and variant. */
    public static Map<String, Object> search(String q, List<String> kinds, List<String> tags, String by, int limit, Filter filter) {
        int most = Math.max(1, Math.min(MOST, limit <= 0 ? 20 : limit));
        Filter f = filter == null ? Filter.NONE : filter;
        List<Item> items = new ArrayList<>();
        for (Item it : items(kinds)) if (f.keeps(it)) items.add(it);
        Map<String, Object> out = Util.obj();
        AddOns.Meaning m = AddOns.meaning();
        if (!by.equals("words") && !q.isBlank()) {
            if (m == null) { if (by.equals("meaning")) note(out, "missing", AddOns.NO_MEANING); }
            else if (!m.ready()) { if (by.equals("meaning")) note(out, "no-embedder", "Search by meaning has no embedder yet: choose one in Site Settings → Semantic index. Found by words instead."); }
            else if (!m.indexed().containsAll(kinds.isEmpty() ? KINDS : kinds)) {   // (2026-12-16) the owner left a list out of the index
                if (by.equals("meaning")) note(out, "not-indexed", "The semantic index doesn't read " + String.join(", ", (kinds.isEmpty() ? KINDS : kinds).stream().filter(k -> !m.indexed().contains(k)).toList())
                        + " (Site Settings → Semantic index). Found by words instead.");
            }
            else {
                try {
                    out.put(Keys.BY, CatalogKeys.MEANING);
                    out.put(Keys.RESULTS, more(byMeaning(m, q, items, tags, most), items, q, f));
                    if (!m.reading().isEmpty()) out.put(Keys.NOTE, m.reading());   // (2026-12-29) a long list of changes is still being read
                    return out;
                } catch (IOException | RuntimeException e) {
                    note(out, "failed", "Search by meaning didn't answer (" + (e.getMessage() == null ? e.toString() : e.getMessage()) + "). Found by words instead.");
                }
            }
        }
        out.put(Keys.BY, CatalogKeys.WORDS);
        out.put(Keys.RESULTS, more(byWords(q, items, tags, most), items, q, f));
        return out;
    }

    /** (2026-12-17) Each result's accuracy (by the filter's formula), source tags, variants and the variant the words match best. */
    private static List<Map<String, Object>> more(List<Map<String, Object>> results, List<Item> items, String q, Filter f) {
        Map<String, Item> by = new LinkedHashMap<>();
        for (Item it : items) by.put(it.kind() + "/" + it.id(), it);
        List<String> words = new ArrayList<>();
        for (String w : q.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) if (w.length() > 1) words.add(w);
        for (Map<String, Object> r : results) {
            Item it = by.get(Util.str(r, Keys.KIND) + "/" + Util.str(r, Keys.ID));
            if (it == null) continue;
            Double a = Accuracy.value(it.item(), f.formula());
            if (a != null) r.put(Keys.ACCURACY, a);
            List<String> src = Sources.of(it.item());
            if (!src.isEmpty()) r.put(CatalogKeys.SOURCES, src);
            List<Object> vs = new ArrayList<>();
            Map<String, Object> best = null;
            int bestHits = 0;
            for (Map<String, Object> v : Variants.list(it.item())) {
                Map<String, Object> vo = Util.obj(Keys.ID, Util.str(v, Keys.ID), Keys.NAME, Util.str(v, Keys.NAME));
                if (!Util.str(v, Keys.DESCRIPTION).isBlank()) vo.put(Keys.DESCRIPTION, Util.str(v, Keys.DESCRIPTION));
                if (!tags(v).isEmpty()) vo.put(Keys.TAGS, tags(v));
                vs.add(vo);
                String vt = (Util.str(v, Keys.NAME) + " " + Util.str(v, Keys.DESCRIPTION) + " " + String.join(" ", tags(v))).toLowerCase(Locale.ROOT);
                int hits = (int) words.stream().filter(vt::contains).count();
                if (hits > bestHits) { bestHits = hits; best = vo; }
            }
            if (!vs.isEmpty()) r.put(Keys.VARIANTS, vs);
            if (best != null) r.put(CatalogKeys.VARIANT, best);
        }
        return results;
    }

    private static void note(Map<String, Object> out, String why, String text) { out.put(CatalogKeys.MEANING, why); out.put(Keys.NOTE, text); }

    private static List<Map<String, Object>> byMeaning(AddOns.Meaning m, String q, List<Item> items, List<String> tags, int most) throws IOException {
        Map<String, Item> now = new LinkedHashMap<>();
        for (Item it : items) if (hasTags(it, tags)) now.put(it.kind() + "/" + it.id(), it);
        List<String> kinds = new ArrayList<>();
        for (Item it : now.values()) if (!kinds.contains(it.kind())) kinds.add(it.kind());
        List<Map<String, Object>> out = new ArrayList<>();
        if (now.isEmpty()) return out;
        double close = m.close();
        // a few more: some may be gone since they were read; with tags, all of them, since the closest may lack the tags
        boolean tagged = tags.stream().anyMatch(t -> !t.isBlank());
        // (2026-12-27) among the videos only the pictures that are 3D scenes count: every picture is asked for, or closer ones would crowd them out
        boolean scenes = kinds.contains("images") && now.values().stream().filter(it -> it.kind().equals("images")).allMatch(it -> isScene(it.item()));
        for (Map<String, Object> hit : m.nearest(q, kinds, tagged || scenes ? Integer.MAX_VALUE : most + 20)) {
            Item it = now.get(Util.str(hit, Keys.KIND) + "/" + Util.str(hit, Keys.ID));
            if (it == null) continue;   // deleted, hidden or filtered out since it was read
            double s = Math.round(Util.num(hit, Keys.SCORE) * 1000) / 1000.0;
            Map<String, Object> r = result(it, s);
            if (s >= close) r.put(CatalogKeys.CLOSE, true);
            out.add(r);
            if (out.size() >= most) break;
        }
        return out;
    }

    /** Every word in what the item reads as; a word in its name counts double. An empty search lists them by name. */
    private static List<Map<String, Object>> byWords(String q, List<Item> items, List<String> tags, int most) {
        WordSearch w = WordSearch.of(q);   // (review 2026-12-23) the same reading, scoring and order as the studio's search
        List<Map<String, Object>> out = new ArrayList<>();
        for (Item it : items) {
            if (!hasTags(it, tags)) continue;
            String t = it.text().toLowerCase(Locale.ROOT);
            if (!w.matches(t)) continue;
            out.add(result(it, w.score(it.name().toLowerCase(Locale.ROOT))));
        }
        return WordSearch.bestFirst(out, most);
    }

    private static boolean hasTags(Item it, List<String> tags) {
        for (String t : tags) if (!t.isBlank() && !it.tags().contains(t.strip().toLowerCase(Locale.ROOT)) && !it.type().equals(t.strip().toLowerCase(Locale.ROOT))) return false;
        return true;
    }

    private static Map<String, Object> result(Item it, double score) {
        return Util.obj(Keys.ID, it.id(), Keys.KIND, it.kind(), Keys.TYPE, it.type(), Keys.NAME, it.name(), Keys.SCORE, score);
    }

    /** (2026-12-18) The Library pages' Sort, for the search too ({@code &sort=}): "" keeps the best match first; az, za by
     *  name; newest, oldest by when it was added (one with no date last). The same choices as the pages' Sort menu. */
    public static final List<String> SORTS = List.of("", "az", "za", "newest", "oldest");
    public static void sortResults(List<Map<String, Object>> results, String sort) {
        if (sort == null || sort.isEmpty()) return;
        Comparator<Map<String, Object>> byName = Comparator.comparing(r -> Util.str(r, Keys.NAME).toLowerCase(Locale.ROOT));
        if (sort.equals("az")) results.sort(byName);
        else if (sort.equals("za")) results.sort(byName.reversed());
        else {
            Comparator<Map<String, Object>> when = Comparator.comparing(CatalogSearch::added);
            if (sort.equals("newest")) when = when.reversed();
            results.sort(Comparator.comparing((Map<String, Object> r) -> added(r).isEmpty()).thenComparing(when));
        }
    }

    private static String added(Map<String, Object> r) {
        Map<String, Map<String, Object>> list = switch (Util.str(r, Keys.KIND)) { case "images" -> Store.IMAGES; case "audio" -> Store.AUDIO; case "videos" -> Store.VIDEOS; default -> Map.of(); };
        Map<String, Object> x = list.get(Util.str(r, Keys.ID));
        return x == null ? "" : Util.str(x, Keys.CREATED);
    }
}
