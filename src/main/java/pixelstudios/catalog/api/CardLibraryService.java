package pixelstudios.catalog.api;

import pixelstudios.http.Response;
import java.util.Map;

/** What can be asked of one library of cards in folders. */
public interface CardLibraryService {
    /** The cards offered to start from. */
    Response samples();

    /** Folders: add one (action ""), "rename" it or "remove" it; null for any other action. */
    Response folders(String action, Map<String, Object> body);

    /** A new card (id ""), or a change to one. */
    Response save(String id, Map<String, Object> body);

    /** Into Recently deleted. */
    Response delete(String id);
}
