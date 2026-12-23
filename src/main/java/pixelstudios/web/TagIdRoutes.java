package pixelstudios.web;

import pixelstudios.catalog.TagIds;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * (2026-12-21, owner) Tag ids (catalog/TagIds): GET /api/tag-ids → {ids: {words: id}} for every tag that has one; POST /api/tag-ids
 * {names: [words…]} → {ids} for those tags, giving each that has none a new id. The page asks when it writes picked tags into
 * its address.
 */
public final class TagIdRoutes {
    private TagIdRoutes() {}

    public static Response route(Request q) throws IOException {
        if (q.parts().size() != 1 || !q.parts().get(0).equals("tag-ids")) return null;
        if (q.method().equals("GET")) return Response.ok(Util.obj("ids", TagIds.all()));
        if (!q.method().equals("POST")) return null;
        if (!(q.body().get("names") instanceof List<?> xs)) return Response.err(400, "Send names: a list of tags.");
        if (xs.size() > TagIds.MAX_ASK) return Response.err(400, "At most " + TagIds.MAX_ASK + " tags at a time.");
        List<String> names = new ArrayList<>();
        for (Object x : xs) if (x instanceof String s) names.add(s);
        return Response.ok(Util.obj("ids", TagIds.of(names)));
    }
}
