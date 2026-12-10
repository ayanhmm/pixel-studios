package pixelstudios.catalog.api;

import pixelstudios.http.Resp;
import java.util.Map;

/** The movable aspects: the named parts a rigged drawing can have. */
public interface AspectService {
    /** Yours first, then the built-in ones (as you changed them). */
    Resp list();

    /** A new part, or a change to one: {id, name, description?, tags, positions?, pivot?}. */
    Resp save(Map<String, Object> body);

    /** Into Recently deleted; a changed built-in part goes back to as built. */
    Resp delete(String id);
}
