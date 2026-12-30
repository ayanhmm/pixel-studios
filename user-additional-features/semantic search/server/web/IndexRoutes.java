package pixelstudios.addons.semantic.web;

import pixelstudios.addons.semantic.api.SemanticKeys;
import pixelstudios.addons.semantic.service.IndexChoices;
import pixelstudios.addons.semantic.service.IndexLimits;
import pixelstudios.addons.semantic.service.Indexer;
import pixelstudios.ai.Embedders;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.io.IOException;
import java.util.Map;

/**
 * Site Settings → Semantic index: {@code GET /semantic-index} (what it reads, how far it is),
 * {@code POST /semantic-index {provider?, min_score?, close_score?, sources?: {<source id>: {on?, fields?}}, max_files?,
 * todo_max?, auto_check?}} ("" turns it off; sources: which of the studio's search sources it reads, and which of their
 * fields; max_files: 64, 256 or 1024; todo_max: 10, 25, 50 or 100; auto_check: whether full checks run by themselves),
 * {@code POST /semantic-index/check} (check everything now: only what differs is read) and
 * {@code POST /semantic-index/rebuild} (forget everything and read it all again). Searching is the studio's own {@code GET /search} and {@code GET /catalog/search}.
 */
public final class IndexRoutes {
    private final Indexer index;

    public IndexRoutes(Indexer index) { this.index = index; }

    public Response route(Request q) throws IOException {
        if (q.is("GET", "semantic-index")) return Response.ok(index.status());
        if (q.is("POST", "semantic-index", "rebuild")) return Response.ok(index.rebuild());
        if (q.is("POST", "semantic-index", "check")) return Response.ok(index.checkNow());
        if (!q.is("POST", "semantic-index")) return null;
        Map<String, Object> b = q.body();
        String bad = error(b);
        if (bad != null) return Response.err(400, bad);
        try { return Response.ok(index.set(b)); }
        catch (IllegalArgumentException e) { return Response.err(400, e.getMessage()); }   // min_score above close_score once held against the saved one
    }

    static String error(Map<String, Object> b) {
        if (b.containsKey(SemanticKeys.PROVIDER)) {
            if (!(b.get(SemanticKeys.PROVIDER) instanceof String p)) return "provider must be the id of an embedder, or \"\" for off.";
            if (!p.isEmpty() && Embedders.name(p) == null) return "There's no locally hosted embedder with that id: add one under Connections → AI agents → Semantic index → ＋ Add.";
        }
        for (String k : new String[] { SemanticKeys.MIN_SCORE, SemanticKeys.CLOSE_SCORE })
            if (b.containsKey(k) && !(b.get(k) instanceof Number n && n.doubleValue() >= 0 && n.doubleValue() <= 1)) return k + " must be a number from 0 to 1.";
        if (b.get(SemanticKeys.MIN_SCORE) instanceof Number lo && b.get(SemanticKeys.CLOSE_SCORE) instanceof Number hi && lo.doubleValue() > hi.doubleValue())
            return "min_score can't be above close_score.";
        if (b.containsKey(SemanticKeys.MAX_FILES) && IndexLimits.pick(b.get(SemanticKeys.MAX_FILES), IndexLimits.MAX_FILES, -1) < 0) return "max_files must be 64, 256 or 1024.";
        if (b.containsKey(SemanticKeys.TODO_MAX) && IndexLimits.pick(b.get(SemanticKeys.TODO_MAX), IndexLimits.TODO_MAX, -1) < 0) return "todo_max must be 10, 25, 50 or 100.";
        if (b.containsKey(SemanticKeys.AUTO_CHECK) && !(b.get(SemanticKeys.AUTO_CHECK) instanceof Boolean)) return "auto_check must be true or false.";
        if (b.containsKey(SemanticKeys.SOURCES)) { String bad = IndexChoices.error(b.get(SemanticKeys.SOURCES)); if (bad != null) return bad; }
        for (String k : b.keySet())
            if (!java.util.List.of(SemanticKeys.PROVIDER, SemanticKeys.MIN_SCORE, SemanticKeys.CLOSE_SCORE, SemanticKeys.SOURCES, SemanticKeys.MAX_FILES, SemanticKeys.TODO_MAX, SemanticKeys.AUTO_CHECK).contains(k)) return "Unknown setting: " + k + ".";
        return null;
    }
}
