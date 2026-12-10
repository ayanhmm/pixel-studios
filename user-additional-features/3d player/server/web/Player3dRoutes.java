package pixelstudios.addons.player3d.web;

import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.addons.player3d.api.ModelService;
import java.io.IOException;

/**
 * The 3D player's routes: {@code POST /api/3d-player/upload} (the .glb, header X-Filename; kept in media/images/models/),
 * {@code POST /api/3d-player/models {name, file, poster (a data: PNG), meta, tags?}} (adds the picture),
 * {@code GET /api/3d-player/models} (what's there).
 */
public final class Player3dRoutes {
    private final ModelService models;

    public Player3dRoutes(ModelService models) { this.models = models; }

    public Resp route(Req q) throws IOException {
        if (q.parts().size() < 2 || !q.parts().get(0).equals("3d-player")) return null;
        if (q.is("POST", "3d-player", "upload")) return models.upload(q);
        if (q.is("POST", "3d-player", "models")) return models.add(q.body());
        if (q.is("GET", "3d-player", "models")) return models.list();
        return null;
    }
}
