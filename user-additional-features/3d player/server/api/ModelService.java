package pixelstudios.addons.player3d.api;

import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.io.IOException;
import java.util.Map;

/** The 3D models: pictures with a .glb of their own. */
public interface ModelService {
    /** A model file sent to the studio, checked and kept in the models folder. */
    Response upload(Request q) throws IOException;

    /** Adds an uploaded model as a picture, or makes an existing one (or a variant of it) again. */
    Response add(Map<String, Object> body) throws IOException;

    /** The pictures that are 3D models. */
    Response list();

    /** At start: posters the studio had cut to their drawing go back whole. */
    void restorePosters();
}
