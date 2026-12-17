package pixelstudios.search;

import pixelstudios.addons.AddOns;
import pixelstudios.addons.IndexSource;
import pixelstudios.search.api.SearchKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The studio's one search across every source (2026-12-16, owner: "when the agent has an index on a certain field, it will
 * simply search the semantic index for his requirements rather than getting the entire index file"): {@code GET
 * /api/search?source=&q=}. The sources the semantic index reads (the owner's choice) are searched by meaning; the others,
 * and all of them without an embedder, by words (every word must be there, "-word" or "not word" must not). Each result says
 * how it was found. The Catalog's own search ({@code catalog.CatalogSearch}) is unchanged.
 */
public final class Search {
    private Search() {}

    /** Most results one search gives. */
    public static final int MOST = 50;
    /** Longest search, in characters. */
    public static final int LONGEST = 1000;

    /** One item found, with the source it came from. */
    private record Hit(IndexSource src, IndexSource.Item item) {}

    /**
     * A search of these sources ([] = all). by: "meaning", "words" or "" (meaning where it can). Answers {results: [{source,
     * id, type, name, text (the start of what it says), score, by, close?, ref?}], note?}: meaning results first, best first, then those found by words.
     */
    public static Map<String, Object> search(String q, List<String> sourceIds, List<String> tags, String by, int limit) {
        int most = Math.max(1, Math.min(MOST, limit <= 0 ? 20 : limit));
        List<IndexSource> sources = new ArrayList<>();
        for (IndexSource s : SearchSources.all()) if (sourceIds.isEmpty() || sourceIds.contains(s.id())) sources.add(s);
        Map<String, Object> out = Util.obj();
        List<String> notes = new ArrayList<>();
        AddOns.Meaning m = AddOns.meaning();
        List<String> byMeaning = new ArrayList<>();
        if (!by.equals(SearchKeys.WORDS) && !q.isBlank() && m != null && m.ready())
            for (IndexSource s : sources) if (m.indexed().contains(s.id())) byMeaning.add(s.id());
        if (by.equals(SearchKeys.MEANING) && byMeaning.size() < sources.size())
            notes.add(m == null ? AddOns.NO_MEANING : !m.ready() ? "Search by meaning has no embedder yet: choose one in Connections → AI agents → Semantic index."
                    : "Not in the semantic index (searched by words): " + String.join(", ", sources.stream().map(IndexSource::id).filter(id -> !byMeaning.contains(id)).toList()) + ".");
        List<Map<String, Object>> results = new ArrayList<>();
        if (!byMeaning.isEmpty()) {
            try { results.addAll(meaning(m, q, sources, byMeaning, tags, most)); }
            catch (IOException | RuntimeException e) {
                notes.add("Search by meaning didn't answer (" + (e.getMessage() == null ? e.toString() : e.getMessage()) + "). Found by words instead.");
                byMeaning.clear();
            }
        }
        if (results.size() < most) {
            List<IndexSource> rest = sources.stream().filter(s -> !byMeaning.contains(s.id())).toList();
            results.addAll(words(q, rest, tags, most - results.size()));
        }
        out.put(Keys.RESULTS, results);
        if (!notes.isEmpty()) out.put(Keys.NOTE, String.join(" ", notes));
        return out;
    }

    private static List<Map<String, Object>> meaning(AddOns.Meaning m, String q, List<IndexSource> sources, List<String> ids, List<String> tags, int most) throws IOException {
        Map<String, Hit> now = new LinkedHashMap<>();
        for (IndexSource s : sources) if (ids.contains(s.id())) for (IndexSource.Item it : s.items().get()) if (hasTags(it, tags)) now.put(s.id() + "/" + it.id(), new Hit(s, it));
        List<Map<String, Object>> out = new ArrayList<>();
        if (now.isEmpty()) return out;
        double close = m.close();
        boolean tagged = tags.stream().anyMatch(t -> !t.isBlank());
        for (Map<String, Object> hit : m.nearest(q, ids, tagged ? Integer.MAX_VALUE : most + 20)) {
            Hit h = now.get(Util.str(hit, Keys.KIND) + "/" + Util.str(hit, Keys.ID));
            if (h == null) continue;   // gone, hidden or filtered out since it was read
            double s = Math.round(Util.num(hit, Keys.SCORE) * 1000) / 1000.0;
            Map<String, Object> r = result(h, s, SearchKeys.MEANING);
            if (s >= close) r.put(SearchKeys.CLOSE, true);
            out.add(r);
            if (out.size() >= most) break;
        }
        return out;
    }

    /** Every word in what the item reads as (all its fields); a word in its name counts double. An empty search lists them by name. */
    static List<Map<String, Object>> words(String q, List<IndexSource> sources, List<String> tags, int most) {
        List<String> want = new ArrayList<>(), not = new ArrayList<>();
        String[] ws = q.toLowerCase(Locale.ROOT).trim().split("\\s+");
        for (int k = 0; k < ws.length; k++) {
            String w = ws[k];
            if (w.isEmpty()) continue;
            if (List.of("not", "no", "without").contains(w) && k + 1 < ws.length) { not.add(ws[++k]); continue; }
            if ((w.startsWith("-") || w.startsWith("!")) && w.length() > 1) { not.add(w.substring(1)); continue; }
            want.add(w);
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (IndexSource s : sources) {
            for (IndexSource.Item it : s.items().get()) {
                if (!hasTags(it, tags)) continue;
                String t = s.text(it, s.fieldIds()).toLowerCase(Locale.ROOT), n = it.name().toLowerCase(Locale.ROOT);
                if (!want.stream().allMatch(t::contains) || not.stream().anyMatch(t::contains)) continue;
                double sc = want.isEmpty() ? 1 : want.stream().mapToDouble(w -> n.contains(w) ? 1 : 0.5).sum() / want.size();
                out.add(result(new Hit(s, it), sc, SearchKeys.WORDS));
            }
        }
        out.sort(Comparator.comparingDouble((Map<String, Object> r) -> -Util.num(r, Keys.SCORE)).thenComparing(r -> Util.str(r, Keys.NAME).toLowerCase(Locale.ROOT)));
        return out.size() > most ? new ArrayList<>(out.subList(0, most)) : out;
    }

    private static boolean hasTags(IndexSource.Item it, List<String> tags) {
        for (String t : tags) if (!t.isBlank() && !it.tags().contains(t.strip().toLowerCase(Locale.ROOT)) && !it.type().equals(t.strip().toLowerCase(Locale.ROOT))) return false;
        return true;
    }

    private static Map<String, Object> result(Hit h, double score, String by) {
        Map<String, Object> r = Util.obj(Keys.SOURCE, h.src().id(), Keys.ID, h.item().id(), Keys.TYPE, h.item().type(), Keys.NAME, h.item().name(), Keys.SCORE, score, Keys.BY, by);
        String t = h.src().text(h.item(), h.src().fieldIds());   // (2026-12-16) a peek at what it says, so a short look needs no second call
        t = t.substring(Math.min(t.length(), h.item().type().length() + 1)).strip();
        if (!t.isEmpty()) r.put(Keys.TEXT, Util.cut(t, 240));
        if (!h.item().ref().isEmpty()) r.put(SearchKeys.REF, h.item().ref());
        return r;
    }

    /** Every source with its fields and whether the semantic index reads it: what GET /api/search/sources answers. */
    public static Map<String, Object> sources() {
        AddOns.Meaning m = AddOns.meaning();
        List<String> indexed = m == null || !m.ready() ? List.of() : m.indexed();
        List<Object> out = new ArrayList<>();
        for (IndexSource s : SearchSources.all()) {
            List<Object> fs = new ArrayList<>();
            for (IndexSource.Field f : s.fields()) fs.add(Util.obj(Keys.ID, f.id(), SearchKeys.LABEL, f.label()));
            out.add(Util.obj(Keys.ID, s.id(), SearchKeys.LABEL, s.label(), SearchKeys.ABOUT, s.about(), SearchKeys.FIELDS, fs, SearchKeys.INDEXED, indexed.contains(s.id())));
        }
        return Util.obj(SearchKeys.SOURCES, out, Keys.NOTE, m == null ? AddOns.NO_MEANING + " Every source is searched by words."
                : !m.ready() ? "No embedder is chosen (Connections → AI agents → Semantic index): every source is searched by words." : "Sources marked indexed are searched by meaning; the others by words.");
    }
}
