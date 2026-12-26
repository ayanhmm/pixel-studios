package pixelstudios.addons.player3d.web;

import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.addons.player3d.api.LookService;
import pixelstudios.addons.player3d.api.ModelService;
import pixelstudios.addons.player3d.api.PreviewService;
import pixelstudios.addons.player3d.api.StageService;
import java.io.IOException;

/**
 * The 3D player's routes: {@code POST /api/3d-player/upload} (the .glb, header X-Filename; kept in media/images/models/),
 * {@code POST /api/3d-player/models {name, file, poster (a data: PNG), meta, tags?}} (adds the picture),
 * {@code POST /api/3d-player/preview {id, picture (a data: PNG, or "" for none)}} (the picture its card shows),
 * {@code POST /api/3d-player/stage {id, scene, picture?}} (a picture made a 3D scene, or its scene changed),
 * {@code GET /api/3d-player/models} (what's there), {@code POST /api/3d-player/look {image_id, views?}} (a picture of a model
 * from chosen angles: {file}, inside user-data/).
 */
public final class Player3dRoutes {
    private final ModelService models;
    private final LookService looks;
    private final PreviewService previews;
    private final StageService stages;

    public Player3dRoutes(ModelService models, LookService looks, PreviewService previews, StageService stages) { this.models = models; this.looks = looks; this.previews = previews; this.stages = stages; }

    public Response route(Request q) throws IOException {
        if (q.parts().size() < 2 || !q.parts().get(0).equals("3d-player")) return null;
        if (q.is("POST", "3d-player", "upload")) return models.upload(q);
        if (q.is("POST", "3d-player", "models")) return models.add(q.body());
        if (q.is("GET", "3d-player", "models")) return models.list();
        if (q.is("POST", "3d-player", "preview")) return previews.set(q.body());
        if (q.is("POST", "3d-player", "stage")) return stages.set(q.body());
        if (q.is("POST", "3d-player", "look")) return looks.look(q.body());
        return null;
    }
}
