package pixelstudios.web;

import pixelstudios.ai.api.CardQueueService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.queues.api.QueueService;
import java.util.List;

/**
 * The waiting lines of work (2026-12-29), outside the lock:
 * {@code GET /api/queues}; {@code POST /api/queues/<line>/pause|resume}; {@code POST /api/queues/jobs/<job>/front|skip|retry};
 * a picture card in its line {@code POST /<reels|projects>/<id>/images/<card>/queue}, its waiting picture
 * {@code …/use-picture} and {@code …/get-again}; a video's missing pictures {@code POST /reels/<id>/queue-missing}.
 */
public final class QueueRoutes {
    private static QueueService lines;
    private static CardQueueService cards;

    /** app.Main calls this before anything runs. */
    public static void use(QueueService lines, CardQueueService cards) {
        QueueRoutes.lines = lines;
        QueueRoutes.cards = cards;
    }

    static Response route(Request q) {
        List<String> p = q.parts();
        boolean post = q.method().equals("POST");
        if (p.size() == 1 && p.get(0).equals("queues") && q.method().equals("GET")) return lines.list();
        if (p.size() == 3 && p.get(0).equals("queues") && post && List.of("pause", "resume").contains(p.get(2))) return lines.pause(p.get(1), p.get(2).equals("pause"));
        if (p.size() == 4 && p.get(0).equals("queues") && p.get(1).equals("jobs") && post) return lines.act(p.get(2), p.get(3));
        if (p.size() == 3 && p.get(0).equals("reels") && p.get(2).equals("queue-missing") && post) return cards.queueMissing(p.get(1));
        if (p.size() == 5 && List.of("reels", "projects").contains(p.get(0)) && p.get(2).equals("images") && post) {
            boolean reel = p.get(0).equals("reels");
            return switch (p.get(4)) {
                case "queue" -> cards.queue(reel, p.get(1), p.get(3));
                case "use-picture" -> cards.use(reel, p.get(1), p.get(3));
                case "get-again" -> cards.again(reel, p.get(1), p.get(3));
                default -> null;
            };
        }
        return null;
    }
}
