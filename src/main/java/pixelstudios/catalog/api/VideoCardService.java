package pixelstudios.catalog.api;

import pixelstudios.http.Response;
import java.util.Map;

/** A project's and a video's video cards. reel: the owner is a video, else a project. Under the lock. */
public interface VideoCardService {
    /** Adds a card, or changes the one whose id is sent: {id?, name, notes?, video?, gen?, from_video?}. from_video (a Catalog → Videos id)
     *  fills the name and notes left blank and links the video when the card has none (2026-12-15). */
    Response save(boolean reel, String ownerId, Map<String, Object> body);

    /** Into Recently deleted; scenes that showed it as their background stop naming it. */
    Response delete(boolean reel, String ownerId, String cardId);

    /** For a method that does nothing to the cards: 404 when there's no such owner, else null. */
    Response unanswered(boolean reel, String ownerId);
}
