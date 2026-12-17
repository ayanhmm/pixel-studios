package pixelstudios.addons.filmeditor.api;

import pixelstudios.http.Response;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/** The editor's own projects (not tied to a studio video). */
public interface FilmProjectService {
    /** Every project, the last changed first. */
    List<Object> projects() throws IOException;

    Response create(Map<String, Object> body);

    Response open(String id);

    Response save(String id, Map<String, Object> body);

    Response delete(String id);

    Response export(String id, Map<String, Object> body) throws IOException;
}
