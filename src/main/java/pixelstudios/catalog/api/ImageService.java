package pixelstudios.catalog.api;

import pixelstudios.http.Response;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

/** Adding pictures to the Catalog and deleting them. */
public interface ImageService {
    /** A raw file, with the name it came with; query: ?name=&tags=&description=&aliases=&source= */
    Response upload(Path upload, String filename, Map<String, String> query) throws IOException;

    /** SVG drawn in code, pasted: {name, svg, tags?, description?, aliases?, source?} */
    Response addCode(Map<String, Object> body) throws IOException;

    /** Into Recently deleted with its variants, refused while something uses it, unless forced (then it is taken off them). */
    Response delete(String id, boolean force) throws IOException;

    /** For a method that does nothing to a picture: 404 when there's no such one, else null. */
    Response unanswered(String id);
}
