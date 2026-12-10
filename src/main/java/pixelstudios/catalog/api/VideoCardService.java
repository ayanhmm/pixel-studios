package pixelstudios.catalog.api;

import pixelstudios.http.Resp;
import java.util.Map;

/** A project's and a video's video cards. reel: the owner is a video, else a project. Under the lock. */
public interface VideoCardService {
    /** Adds a card, or changes the one whose id is sent. */
    Resp save(boolean reel, String ownerId, Map<String, Object> body);

    /** Into Recently deleted; scenes that showed it as their background stop naming it. */
    Resp delete(boolean reel, String ownerId, String cardId);

    /** For a method that does nothing to the cards: 404 when there's no such owner, else null. */
    Resp unanswered(boolean reel, String ownerId);
}
