package pixelstudios.addons.player3d.api;

import pixelstudios.http.Response;
import java.io.IOException;
import java.util.Map;

/** The preview picture of a 3D model: what its card shows instead of the model's own poster. */
public interface PreviewService {
    /** Keeps {picture: a data: PNG} as the preview of the model {id}; an empty picture takes the preview off again. */
    Response set(Map<String, Object> body) throws IOException;
}
