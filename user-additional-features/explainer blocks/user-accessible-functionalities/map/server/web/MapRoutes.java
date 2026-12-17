package pixelstudios.addons.explainerblocks.map.web;

import pixelstudios.addons.explainerblocks.map.service.MapOutlines;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.util.Util;
import java.io.IOException;

/** The map block's route: GET /api/explainer-blocks/maps → {maps: [{name, url, size}], folder}. */
public final class MapRoutes {
    private MapRoutes() {}

    public static Response route(Request q) throws IOException {
        if (!q.is("GET", "explainer-blocks", "maps")) return null;
        return Response.ok(Util.obj("maps", MapOutlines.list(), "folder", "user-data/explainer-blocks/maps"));
    }
}
