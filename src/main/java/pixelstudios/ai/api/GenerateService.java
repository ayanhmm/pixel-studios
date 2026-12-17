package pixelstudios.ai.api;

import pixelstudios.http.Response;

/** A card's file got from a prompt. Called outside the lock (searching, downloading, scoring). */
public interface GenerateService {
    /** Makes the file of one card. isReel: a video's card, else a project's; video: a video card, else a picture card. */
    Response generate(boolean isReel, String ownerId, boolean video, String cardId);
}
