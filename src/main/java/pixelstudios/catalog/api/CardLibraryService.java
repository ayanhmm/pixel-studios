package pixelstudios.catalog.api;

import pixelstudios.http.Resp;
import java.util.Map;

/** What can be asked of one library of cards in folders. */
public interface CardLibraryService {
    /** The cards offered to start from. */
    Resp samples();

    /** Folders: add one (action ""), "rename" it or "remove" it; null for any other action. */
    Resp folders(String action, Map<String, Object> body);

    /** A new card (id ""), or a change to one. */
    Resp save(String id, Map<String, Object> body);

    /** Into Recently deleted. */
    Resp delete(String id);
}
