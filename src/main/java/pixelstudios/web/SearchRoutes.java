package pixelstudios.web;

import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.search.Search;
import pixelstudios.search.SearchSources;
import pixelstudios.search.api.SearchKeys;
import pixelstudios.util.Keys;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The studio's one search across every source (2026-12-16): {@code GET /search/sources} lists them, with their fields and
 * whether the semantic index reads them; {@code GET /search?source=images,guides&q=&tags=&by=meaning|words&limit=} finds
 * items. Outside the lock: a search by meaning waits on the embedder. Auto-pilot's search_studio and the AI agents ask it.
 */
public final class SearchRoutes {
    private SearchRoutes() {}

    static Response route(Request q) {
        if (q.is("GET", "search", "sources")) return Response.ok(Search.sources());
        if (!q.is("GET", "search")) return null;
        Map<String, String> p = q.query();
        List<String> sources = list(p.get(Keys.SOURCE));
        List<String> known = SearchSources.all().stream().map(s -> s.id()).toList();
        for (String s : sources) if (!known.contains(s)) return Response.err(400, "No source " + s + ". The sources: " + String.join(", ", known) + ".");
        String by = p.getOrDefault(Keys.BY, "");
        if (!List.of("", SearchKeys.MEANING, SearchKeys.WORDS).contains(by)) return Response.err(400, "by must be meaning or words.");
        int limit;
        try { limit = Integer.parseInt(p.getOrDefault(SearchKeys.LIMIT, "20").strip()); }
        catch (NumberFormatException e) { limit = -1; }
        if (limit < 1 || limit > Search.MOST) return Response.err(400, "limit must be a whole number from 1 to " + Search.MOST + ".");
        String words = p.getOrDefault(Keys.Q, "").strip();
        if (words.length() > Search.LONGEST) return Response.err(400, "q is at most " + Search.LONGEST + " characters.");   // (self-review) a search is words, not a document
        return Response.ok(Search.search(words, sources, list(p.get(Keys.TAGS)), by, limit));
    }

    private static List<String> list(String s) {
        List<String> out = new ArrayList<>();
        if (s != null) for (String x : s.split(",")) if (!x.isBlank()) out.add(x.strip());
        return out;
    }
}
