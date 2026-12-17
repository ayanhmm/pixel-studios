package pixelstudios.web;

import pixelstudios.catalog.CatalogSearch;
import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.util.Keys;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The Catalog's one search (2026-12-13): {@code GET /catalog/search?q=&kind=images,audio&tags=&by=meaning|words&limit=}.
 * Outside the lock: a search by meaning waits on the embedder. Catalog's "By meaning" and Auto-pilot's Catalog search ask it.
 */
public final class CatalogSearchRoutes {
    private CatalogSearchRoutes() {}

    static Response route(Request q) {
        if (!q.is("GET", "catalog", "search")) return null;
        Map<String, String> p = q.query();
        List<String> kinds = list(p.get(Keys.KIND));
        for (String k : kinds) if (!CatalogSearch.KINDS.contains(k)) return Response.err(400, "kind must be images, audio or videos (or several, with commas).");
        String by = p.getOrDefault(Keys.BY, "");
        if (!List.of("", CatalogKeys.MEANING, CatalogKeys.WORDS).contains(by)) return Response.err(400, "by must be meaning or words.");
        int limit;
        try { limit = Integer.parseInt(p.getOrDefault(CatalogKeys.LIMIT, "20").strip()); }
        catch (NumberFormatException e) { limit = -1; }
        if (limit < 1 || limit > CatalogSearch.MOST) return Response.err(400, "limit must be a whole number from 1 to " + CatalogSearch.MOST + ".");
        return Response.ok(CatalogSearch.search(p.getOrDefault(Keys.Q, "").strip(), kinds, list(p.get(Keys.TAGS)), by, limit));
    }

    private static List<String> list(String s) {
        List<String> out = new ArrayList<>();
        if (s != null) for (String x : s.split(",")) if (!x.isBlank()) out.add(x.strip());
        return out;
    }
}
