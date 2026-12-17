package pixelstudios.addons.player3d.api;

import pixelstudios.http.Response;
import java.io.IOException;
import java.util.Map;

/** A picture of a 3D object from chosen angles, for anything that wants to look at one (Auto-pilot asks through the route). */
public interface LookService {
    /** {@code {image_id, views?}}: draws the object (headless Chrome; changes nothing) and answers {@code {file}}, the picture's path inside user-data/. */
    Response look(Map<String, Object> body) throws IOException;
}
