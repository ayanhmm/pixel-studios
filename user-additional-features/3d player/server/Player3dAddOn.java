package pixelstudios.addons.player3d;

import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.addons.AddOns;
import pixelstudios.addons.player3d.api.LookService;
import pixelstudios.addons.player3d.api.ModelService;
import pixelstudios.addons.player3d.api.SceneEmbedder;
import pixelstudios.addons.player3d.dao.ModelFiles;
import pixelstudios.addons.player3d.movements.Player3dMovements;
import pixelstudios.addons.player3d.movements.Player3dPoses;
import pixelstudios.addons.player3d.service.LookServiceImpl;
import pixelstudios.addons.player3d.service.ModelServiceImpl;
import pixelstudios.addons.player3d.service.PreviewServiceImpl;
import pixelstudios.addons.player3d.service.SceneEmbedderImpl;
import pixelstudios.addons.player3d.service.StageServiceImpl;
import pixelstudios.addons.player3d.web.Player3dRoutes;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * The 3D player as an add-on (2026-12-03): 3D characters (.glb) as pictures that play in scenes.
 *
 * <p>A model is a picture of the studio's own kind, with one more field: {@code model} (the .glb's path inside user-data/)
 * and {@code model_meta}. Its {@code file} is the poster (a PNG made when it was added, from the same view the player uses),
 * so everything that knows pictures (Catalog, cards, thumbnails, exports) keeps working, and a studio without this add-on
 * shows the poster. Routes: {@code POST /api/3d-player/upload} (the .glb, header X-Filename; kept in media/images/models/),
 * {@code POST /api/3d-player/models {name, file, poster (a data: PNG), meta, tags?}} (adds the picture),
 * {@code GET /api/3d-player/models} (what's there), {@code POST /api/3d-player/look} (a model seen from chosen angles). A scene about to be rendered gets the runtime, three.js and its models put
 * inside it ({@link AddOns.SceneHtml}), because the renderer takes one HTML page and nothing else.
 */
public final class Player3dAddOn implements AddOns.Server, AddOns.SceneHtml {
    private final ModelService models = new ModelServiceImpl();
    private final SceneEmbedder scenes = new SceneEmbedderImpl();
    private final Player3dRoutes routes = new Player3dRoutes(models, new LookServiceImpl(), new PreviewServiceImpl(), new StageServiceImpl());

    public Player3dAddOn() {}

    @Override public boolean isUpload(String method, List<String> parts) {
        return method.equals("POST") && parts.equals(List.of("3d-player", "upload"));
    }

    @Override public void start() { models.restorePosters(); }

    @Override public List<Map<String, Object>> movements() { return Player3dMovements.all(); }
    @Override public List<Map<String, Object>> poses() { return Player3dPoses.poses(); }

    @Override public List<Map<String, Object>> aspects() { return Player3dPoses.aspects(); }

    @Override public Map<String, Path> served() { return Map.of(".glb", ModelFiles.modelsDir(), ".gltf", ModelFiles.modelsDir()); }

    @Override public Response route(Request q) throws IOException { return routes.route(q); }

    @Override public String expand(String html) throws IOException { return scenes.expand(html); }
}
