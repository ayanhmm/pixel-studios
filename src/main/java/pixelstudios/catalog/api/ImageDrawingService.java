package pixelstudios.catalog.api;

import pixelstudios.http.Resp;
import java.io.IOException;
import java.util.Map;

/** Changing a picture's drawing itself. */
public interface ImageDrawingService {
    /** Its drawing changed on the drawing desk ({svg}), or back to the one before ({undo: true}). */
    Resp changeSvg(String id, Map<String, Object> body) throws IOException;

    /** Cuts a see-through picture's empty margins: {x, y, w, h}. */
    Resp crop(String id, Map<String, Object> body) throws IOException;
}
