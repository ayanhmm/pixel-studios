package pixelstudios.web;

import pixelstudios.catalog.api.MediaFindService;
import pixelstudios.catalog.validation.MediaFindValidator;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * (2026-12-28) {@code GET /api/images/find?q=&tags=&kind=&ids=&sort=&first=&hidden=1&page=&per=&fields=ids}, the same for
 * {@code /api/audio/find}, and {@code POST} with those as a body (for a long list of ids): one page of the pictures or
 * sounds that match, {items, total, page, per, pages}. The pickers and the Library's Images and Audio pages ask it.
 * Asked before MediaRoutes, under the lock.
 */
public final class MediaFindRoutes {
    private static MediaFindService finder;

    /** app.RouteWiring calls this before anything runs. */
    public static void use(MediaFindService finder) { MediaFindRoutes.finder = finder; }

    public static Response route(Request q) {
        if (q.parts().size() != 2 || !q.parts().get(1).equals("find") || !(q.method().equals("GET") || q.method().equals("POST"))) return null;
        String list = q.parts().get(0);
        if (!list.equals("images") && !list.equals("audio")) return null;
        Map<String, Object> in = new LinkedHashMap<>(q.query());
        if (q.method().equals("POST")) in.putAll(q.body());
        MediaFindValidator.Read r = MediaFindValidator.read(list, in);
        return r.error() != null ? Response.err(400, r.error()) : Response.ok(finder.find(r.find()));
    }
}
