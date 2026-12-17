package pixelstudios.addons.player3d.web;

import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.addons.player3d.api.LookService;
import pixelstudios.addons.player3d.api.ModelService;
import java.io.IOException;

/**
 * The 3D player's routes: {@code POST /api/3d-player/upload} (the .glb, header X-Filename; kept in media/images/models/),
 * {@code POST /api/3d-player/models {name, file, poster (a data: PNG), meta, tags?}} (adds the picture),
 * {@code GET /api/3d-player/models} (what's there), {@code POST /api/3d-player/look {image_id, views?}} (a picture of a model
 * from chosen angles: {file}, inside user-data/).
 */
public final class Player3dRoutes {
    private final ModelService models;
    private final LookService looks;

    public Player3dRoutes(ModelService models, LookService looks) { this.models = models; this.looks = looks; }

    public Response route(Request q) throws IOException {
        if (q.parts().size() < 2 || !q.parts().get(0).equals("3d-player")) return null;
        if (q.is("POST", "3d-player", "upload")) return models.upload(q);
        if (q.is("POST", "3d-player", "models")) return models.add(q.body());
        if (q.is("GET", "3d-player", "models")) return models.list();
        if (q.is("POST", "3d-player", "look")) return looks.look(q.body());
        return null;
    }
}
