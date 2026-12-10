package pixelstudios.addons.filmeditor.api;

import pixelstudios.http.Resp;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/** The editor's own projects (not tied to a studio video). */
public interface FilmProjectService {
    /** Every project, the last changed first. */
    List<Object> projects() throws IOException;

    Resp create(Map<String, Object> body);

    Resp open(String id);

    Resp save(String id, Map<String, Object> body);

    Resp delete(String id);

    Resp export(String id, Map<String, Object> body) throws IOException;
}
