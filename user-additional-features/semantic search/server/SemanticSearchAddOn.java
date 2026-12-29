package pixelstudios.addons.semantic;

import pixelstudios.addons.AddOns;
import pixelstudios.addons.semantic.api.SemanticKeys;
import pixelstudios.addons.semantic.service.Indexer;
import pixelstudios.addons.semantic.web.IndexRoutes;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * The semantic search add-on (2026-12-13, owner): things found by what they mean. An embedder (a locally hosted model of
 * the embedder role, chosen in Site Settings → Semantic index) reads what each item is, for the sources and
 * fields the owner chose there (the Catalog's pictures, sounds and videos unless they chose more); a search's words are
 * read the same way and the closest items come first. The studio's searches ({@code /search}, {@code /catalog/search})
 * ask it ({@link AddOns.Meaning}) and go by words without it.
 */
public final class SemanticSearchAddOn implements AddOns.Server, AddOns.Meaning {
    private final Indexer index = new Indexer();
    private final IndexRoutes routes = new IndexRoutes(index);

    public SemanticSearchAddOn() {}

    @Override public void start() { index.start(); }

    @Override public Response route(Request q) throws IOException { return routes.route(q); }

    /** The page learns whether searching by meaning is ready (Catalog's By meaning). */
    @Override public Map<String, Object> config() { return Map.of(SemanticKeys.ADDON, Util.obj(SemanticKeys.READY, index.ready())); }

    @Override public boolean ready() { return index.ready(); }

    @Override public List<Map<String, Object>> nearest(String words, List<String> kinds, int most) throws IOException { return index.nearest(words, kinds, most); }

    @Override public double close() { return index.close(); }

    /** The sources the owner chose to index (2026-12-16); the studio searches the others by words. */
    @Override public List<String> indexed() { return index.indexed(); }

    /** (2026-12-29) "Still reading new items" while a long to-do list or a check is read in the background. */
    @Override public String reading() { return index.reading(); }
}
