package pixelstudios.catalog.api;

import pixelstudios.http.Resp;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

/** The Catalog's sounds. */
public interface AudioService {
    /** A raw file, with the name it came with; query: ?name=&kind=music|voice&tags= */
    Resp upload(Path upload, String filename, Map<String, String> query) throws IOException;

    /** Rename, kind, a note (for example its licence), details. */
    Resp edit(String id, Map<String, Object> body) throws IOException;

    /** Into Recently deleted, unless something uses it. */
    Resp delete(String id) throws IOException;

    /** For a method that does nothing to a sound: 404 when there's no such one, else null. */
    Resp unanswered(String id);
}
