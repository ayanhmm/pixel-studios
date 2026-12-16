package pixelstudios.addons.explainerblocks.map.web;

import pixelstudios.addons.explainerblocks.map.service.MapOutlines;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.util.U;
import java.io.IOException;

/** The map block's route: GET /api/explainer-blocks/maps → {maps: [{name, url, size}], folder}. */
public final class MapRoutes {
    private MapRoutes() {}

    public static Resp route(Req q) throws IOException {
        if (!q.is("GET", "explainer-blocks", "maps")) return null;
        return Resp.ok(U.obj("maps", MapOutlines.list(), "folder", "user-data/explainer-blocks/maps"));
    }
}
