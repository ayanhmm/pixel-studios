package pixelstudios.catalog.api;

import pixelstudios.http.Response;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

/** Adding a variant to a picture. */
public interface VariantAddService {
    /** Drawn on the desk (or pasted SVG code). */
    Response draw(String imageId, Map<String, Object> body) throws IOException;

    /** A file from the Mac; query: ?name=&description=&tags= */
    Response upload(String imageId, Path upload, String filename, Map<String, String> query) throws IOException;

    /** Another file in the place of a variant's picture (or the default's): cropped or resized. Not for drawings and 3D models. */
    Response replace(String imageId, String variantId, Path upload, String filename) throws IOException;
}
