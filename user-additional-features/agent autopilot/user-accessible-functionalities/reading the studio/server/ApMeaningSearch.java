package pixelstudios.addons.autopilot.reading;

import pixelstudios.addons.autopilot.tools.ApCatalogMatch;
import pixelstudios.addons.autopilot.tools.ApTools;
import pixelstudios.http.Resp;
import pixelstudios.util.Keys;
import pixelstudios.util.U;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * search_catalog by meaning (2026-12-13, owner): asks the studio's one Catalog search (GET /catalog/search?by=meaning),
 * never the semantic search add-on itself, so Auto-pilot works with or without it. When that search could only go by
 * words (no add-on, no embedder, the embedder didn't answer), search_catalog's own word search answers instead. The
 * hits keep everything search_catalog gives (variants, cards, scores…); only the order and "match"/"close" come from here.
 */
final class ApMeaningSearch {
    private ApMeaningSearch() {}

    /** The hits by meaning per list ("images", "audio", "videos"), closest first, each {id, score, close?}; null when the
     *  studio searched by words. */
    static Map<String, List<Map<String, Object>>> ranked(String query, String kind) throws IOException {
        if (query.isBlank()) return null;
        String k = kind.equals("image") ? "images" : kind.equals("video") ? "videos" : kind;
        if (!k.isBlank() && !List.of("images", "audio", "videos").contains(k)) return null;
        Map<String, String> q = new LinkedHashMap<>(Map.of(Keys.Q, query, Keys.BY, "meaning", "limit", "50"));
        if (!k.isBlank()) q.put(Keys.KIND, k);
        Resp r = ApTools.api("GET", null, q, "catalog", "search");
        if (r.status() != 200) return null;
        Map<String, Object> found = U.map(r.body());
        if (!"meaning".equals(U.str(found, Keys.BY))) return null;
        Map<String, List<Map<String, Object>>> out = new LinkedHashMap<>();
        for (Map<String, Object> hit : U.maps(found.get(Keys.RESULTS))) out.computeIfAbsent(U.str(hit, Keys.KIND), z -> new ArrayList<>()).add(hit);
        return out;
    }

    /** The Catalog items of these hits, in the hits' order (gone or hidden ones left out). */
    static List<Map<String, Object>> items(List<Map<String, Object>> hits, List<Map<String, Object>> list) {
        Map<String, Map<String, Object>> byId = new LinkedHashMap<>();
        for (Map<String, Object> x : list) if (!U.truthy(x, Keys.HIDDEN)) byId.put(U.str(x, Keys.ID), x);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> h : hits) { Map<String, Object> x = byId.get(U.str(h, Keys.ID)); if (x != null) out.add(x); }
        return out;
    }

    /** Whether none of these hits is an item (shown, with all the tags) of these lists: then words answer instead. */
    static boolean none(Map<String, List<Map<String, Object>>> hits, Map<String, Object> state, List<String> kinds, List<String> tags) {
        for (String k : kinds)
            for (Map<String, Object> x : items(hits.getOrDefault(k, List.of()), U.maps(state.get(k)))) if (ApCatalogMatch.hasTags(x, tags)) return false;
        return true;
    }

    /** Puts how close it came (match, 0 to 1) and "close" on one hit of search_catalog. */
    static void mark(Map<String, Object> h, List<Map<String, Object>> hits) {
        for (Map<String, Object> m : hits == null ? List.<Map<String, Object>>of() : hits) {
            if (!U.str(m, Keys.ID).equals(U.str(h, Keys.ID))) continue;
            h.put("match", m.get(Keys.SCORE));
            if (U.truthy(m, "close")) h.put("close", true);
            return;
        }
    }

    /** The line before the hits: how they're ordered, and what a close match means. */
    static String header(Map<String, Object> out) {
        long close = out.values().stream().flatMap(v -> U.maps(v).stream()).filter(h -> U.truthy(h, "close")).count();
        return "Found by meaning, closest first (match: 0 to 1). " + (close > 0
                ? close + " marked close: close enough to use as it is, so use one rather than make a near copy (look at a picture first)."
                : "None is a close match: if none fits what's asked, make it new.") + "\n";
    }
}
