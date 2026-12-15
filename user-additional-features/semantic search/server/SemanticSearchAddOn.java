package pixelstudios.addons.semantic;

import pixelstudios.addons.AddOns;
import pixelstudios.addons.semantic.api.SemanticKeys;
import pixelstudios.addons.semantic.service.Indexer;
import pixelstudios.addons.semantic.web.IndexRoutes;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.util.U;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * The semantic search add-on (2026-12-13, owner): Catalog items found by what they mean. An embedder (a locally hosted
 * model of the embedder role, chosen in Connections → AI agents → Semantic index) reads what each item is; a search's
 * words are read the same way and the closest items come first. The studio's one Catalog search asks it
 * ({@link AddOns.Meaning}) and goes by words without it.
 */
public final class SemanticSearchAddOn implements AddOns.Server, AddOns.Meaning {
    private final Indexer index = new Indexer();
    private final IndexRoutes routes = new IndexRoutes(index);

    public SemanticSearchAddOn() {}

    @Override public void start() { index.start(); }

    @Override public Resp route(Req q) throws IOException { return routes.route(q); }

    /** The page learns whether searching by meaning is ready (Catalog's By meaning). */
    @Override public Map<String, Object> config() { return Map.of(SemanticKeys.ADDON, U.obj(SemanticKeys.READY, index.ready())); }

    @Override public boolean ready() { return index.ready(); }

    @Override public List<Map<String, Object>> nearest(String words, List<String> kinds, int most) throws IOException { return index.nearest(words, kinds, most); }

    @Override public double close() { return index.close(); }
}
