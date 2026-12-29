package pixelstudios.ai.api;

import pixelstudios.http.Response;

/** (2026-12-29) Picture cards got from their connection's line, waiting for an OK. Called outside the lock. */
public interface CardQueueService {
    /** Puts one picture card in its connection's line. isReel: a video's card, else a project's. */
    Response queue(boolean isReel, String ownerId, String cardId);
    /** A video's missing pictures (its own, and its project's that its scenes name), each in its line. */
    Response queueMissing(String reelId);
    /** The picture waiting for an OK goes on the card. */
    Response use(boolean isReel, String ownerId, String cardId);
    /** The waiting picture is let go and the card goes back in line. */
    Response again(boolean isReel, String ownerId, String cardId);
}
