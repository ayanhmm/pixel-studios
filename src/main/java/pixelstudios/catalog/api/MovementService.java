package pixelstudios.catalog.api;

import pixelstudios.http.Response;
import java.util.Map;

/** The movements: the built-in ones and the owner's own. */
public interface MovementService {
    /** All of them. */
    Response list();

    /** A new one, a change to one of the owner's (by id), or a built-in one's ways for kinds of picture. */
    Response save(Map<String, Object> body);

    /** One of the owner's, into Recently deleted, unless something uses it. */
    Response delete(String id);
}
