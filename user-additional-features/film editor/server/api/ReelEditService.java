package pixelstudios.addons.filmeditor.api;

import pixelstudios.http.Response;
import java.io.IOException;
import java.util.Map;

/** A studio video's edit list: opening it as a timeline, keeping it and forgetting it. */
public interface ReelEditService {
    /** Its edit list (the saved one, else one laid out as Compile joins it), after making each scene's piece ready. */
    Response open(String rid) throws IOException;

    /** Keeps the edit list sent as {doc}. */
    Response save(String rid, Map<String, Object> body);

    /** Forgets it (back to how Compile lays it out). */
    Response forget(String rid);
}
