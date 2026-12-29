package pixelstudios.catalog.api;

import pixelstudios.http.Response;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

/** The Catalog's sounds. */
public interface AudioService {
    /** A raw file, with the name it came with; query: ?name=&kind=music|voice&tags=&description=&aliases=&source= */
    Response upload(Path upload, String filename, Map<String, String> query) throws IOException;

    /** Rename, kind, a note (for example its licence), details, trigger words (a sound effect's). */
    Response edit(String id, Map<String, Object> body) throws IOException;

    /** Into Recently deleted, refused while something uses it, unless forced (then it is taken off them). */
    Response delete(String id, boolean force) throws IOException;

    /** (2026-12-11) The sound effects a scene's spoken words suggest, at the words: {words: [word or {word, start?}],
     *  sfx?: the scene's sounds now} → {suggestions: [{n, word, at?, audio, name, volume, when, trigger}]}. Changes nothing. */
    Response suggest(Map<String, Object> body);

    /** For a method that does nothing to a sound: 404 when there's no such one, else null. */
    Response unanswered(String id);
}
