package pixelstudios.web;

import pixelstudios.catalog.Accuracy;
import pixelstudios.catalog.CatalogSearch;
import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.util.Keys;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The Catalog's one search (2026-12-13): {@code GET /catalog/search?q=&kind=images,audio&tags=&by=meaning|words&limit=}
 * and (2026-12-17) {@code &min_accuracy=0-100&formula=&unscored=keep|drop&sources=a,b}, and (2026-12-18) {@code &sort=az|za|newest|oldest}
 * (the Library pages' Sort menu; left out: best match first).
 * Outside the lock: a search by meaning waits on the embedder. The Library's "Semantic search" and Auto-pilot's Catalog search ask it.
 *
 * <p>(2026-12-18) The pages it serves are the Library now (audios, images, videos), so its address is
 * {@code GET /library/search} (same parameters, same answer). {@code GET /catalog/search} is <b>deprecated</b>: it still works,
 * unchanged, for anything that already asks it, but new code should use {@code /library/search}.</p>
 */
public final class CatalogSearchRoutes {
    private CatalogSearchRoutes() {}

    static Response route(Request q) {
        if (!q.is("GET", "library", "search") && !q.is("GET", "catalog", "search")) return null;   // catalog/search: deprecated, see above
        Map<String, String> p = q.query();
        List<String> kinds = list(p.get(Keys.KIND));
        for (String k : kinds) if (!CatalogSearch.KINDS.contains(k)) return Response.err(400, "kind must be images, audio or videos (or several, with commas).");
        String by = p.getOrDefault(Keys.BY, "");
        if (!List.of("", CatalogKeys.MEANING, CatalogKeys.WORDS).contains(by)) return Response.err(400, "by must be meaning or words.");
        int limit;
        try { limit = Integer.parseInt(p.getOrDefault(CatalogKeys.LIMIT, "20").strip()); }
        catch (NumberFormatException e) { limit = -1; }
        if (limit < 1 || limit > CatalogSearch.MOST) return Response.err(400, "limit must be a whole number from 1 to " + CatalogSearch.MOST + ".");
        Double min;
        try { min = Accuracy.min(p.get(CatalogKeys.MIN_ACCURACY)); } catch (IllegalArgumentException e) { return Response.err(400, e.getMessage()); }
        String formula = p.getOrDefault(CatalogKeys.FORMULA, "").strip(), bad = Accuracy.check(formula);
        if (bad != null) return Response.err(400, bad);
        String unscored = p.getOrDefault(CatalogKeys.UNSCORED, "keep");
        if (!List.of("keep", "drop").contains(unscored)) return Response.err(400, "unscored is keep or drop (items with no accuracy score).");
        String sort = p.getOrDefault(CatalogKeys.SORT, "").strip();
        if (!CatalogSearch.SORTS.contains(sort)) return Response.err(400, "sort is az, za, newest or oldest (or left out: best match first).");
        CatalogSearch.Filter f = new CatalogSearch.Filter(min, formula, unscored.equals("drop"), list(p.get(CatalogKeys.SOURCES)));
        Map<String, Object> out = CatalogSearch.search(p.getOrDefault(Keys.Q, "").strip(), kinds, list(p.get(Keys.TAGS)), by, limit, f);
        if (!sort.isEmpty() && out.get(Keys.RESULTS) instanceof List<?> rs) {   // (2026-12-18) the pages' Sort: the matches found, in that order
            List<Map<String, Object>> sorted = new ArrayList<>(pixelstudios.util.Util.maps(rs));
            CatalogSearch.sortResults(sorted, sort);
            out.put(Keys.RESULTS, sorted);
            out.put(CatalogKeys.SORT, sort);
        }
        return Response.ok(out);
    }

    private static List<String> list(String s) {
        List<String> out = new ArrayList<>();
        if (s != null) for (String x : s.split(",")) if (!x.isBlank()) out.add(x.strip());
        return out;
    }
}
