package pixelstudios.addons.player3d.api;

import pixelstudios.http.Response;
import java.io.IOException;
import java.util.Map;

/** 3D scenes: a picture of the library that also carries a land, a cast and the camera's shots, and plays behind a scene. */
public interface StageService {
    /** Keeps {scene} on the picture {id}; {picture} (a data: PNG), when sent, takes the place of the one it shows. */
    Response set(Map<String, Object> body) throws IOException;
}
