package pixelstudios.web;

import pixelstudios.util.Keys;
import pixelstudios.catalog.api.CatalogVideoService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.util.List;

/** Catalog → Videos: the routes. */
public final class CatalogVideoRoutes {
    private CatalogVideoRoutes() {}

    private static CatalogVideoService service;

    /** app.Main calls this before anything runs. */
    public static void use(CatalogVideoService service) {
        CatalogVideoRoutes.service = service;
    }

    // ------------------------------------------------------------ bringing videos in (outside the lock)
    static Response upload(Request q) {
        return service.upload(q.upload(), q.filename(), q.query());
    }

    // ------------------------------------------------------------ renaming, tags, deleting (under the lock)
    static Response route(Request q) {
        List<String> parts = q.parts();
        if (parts.size() != 2 || !parts.get(0).equals("videos") || List.of("upload", "commons").contains(parts.get(1))) return null;
        String id = parts.get(1);
        if (q.method().equals("POST")) return service.edit(id, q.body());
        if (q.method().equals("DELETE")) return service.delete(id, "1".equals(q.query().get(Keys.FORCE)));
        return service.unanswered(id);
    }
}
