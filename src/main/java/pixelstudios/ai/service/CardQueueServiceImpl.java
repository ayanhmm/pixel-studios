package pixelstudios.ai.service;

import pixelstudios.ai.CardPictures;
import pixelstudios.ai.api.CardQueueService;
import pixelstudios.http.Response;
import pixelstudios.queues.api.QueueService;

/** Picture cards in their connection's line ({@code ai.CardPictures}), through the waiting lines (2026-12-29). */
public final class CardQueueServiceImpl implements CardQueueService {
    private final QueueService lines;

    public CardQueueServiceImpl(QueueService lines) { this.lines = lines; }

    @Override public Response queue(boolean isReel, String ownerId, String cardId) { return CardPictures.queue(lines, isReel, ownerId, cardId); }
    @Override public Response queueMissing(String reelId) { return CardPictures.queueMissing(lines, reelId); }
    @Override public Response use(boolean isReel, String ownerId, String cardId) { return CardPictures.use(isReel, ownerId, cardId); }
    @Override public Response again(boolean isReel, String ownerId, String cardId) { return CardPictures.again(lines, isReel, ownerId, cardId); }
}
