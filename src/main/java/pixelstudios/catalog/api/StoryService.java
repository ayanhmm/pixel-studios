package pixelstudios.catalog.api;

import pixelstudios.http.Response;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

/**
 * The characters, places and things of a story. Whose they are is said by two arguments, one of them null: a video's own
 * (reel) or a project's common ones (project). Called under Store.LOCK.
 */
public interface StoryService {
    /** The saved project with this id, or null. */
    Map<String, Object> findProject(String id);

    /** The owner's own card with this id, or null. */
    Map<String, Object> find(Map<String, Object> reel, Map<String, Object> project, String id);

    /** A new card, or a change to one: {id?, kind, name, notes, gen?, from_image?, variant?}. from_image (a Catalog → Images id)
     *  fills the name, kind and notes left blank and links the picture when the card has none (2026-12-15). */
    Response save(Map<String, Object> reel, Map<String, Object> project, Map<String, Object> body);

    /** The card, into Recently deleted. */
    Response delete(Map<String, Object> reel, Map<String, Object> project, Map<String, Object> card);

    /** Its picture: one of your images (from_image, variant), or the uploaded file. */
    Response setPicture(Map<String, Object> reel, Map<String, Object> project, Map<String, Object> card,
                    Map<String, String> query, Map<String, Object> body, Path upload, String filename) throws IOException;

    /** {site}: the card waits for a picture from that image site. */
    Response awaitPicture(Map<String, Object> reel, Map<String, Object> project, Map<String, Object> card, Map<String, Object> body);

    /** It stops waiting. */
    Response cancelAwait(Map<String, Object> reel, Map<String, Object> project, Map<String, Object> card);
}
