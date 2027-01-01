package pixelstudios.web;

import pixelstudios.ai.api.CardQueueService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.queues.api.QueueService;
import java.util.List;
import java.util.Map;
import pixelstudios.ai.Limits;
import pixelstudios.ai.Models;
import pixelstudios.util.Clock;
import pixelstudios.util.Util;
import pixelstudios.voices.VoiceJobs;

/**
 * The waiting lines of work (2026-12-29), outside the lock:
 * {@code GET /api/queues}; {@code POST /api/queues/<line>/pause|resume}; {@code POST /api/queues/jobs/<job>/front|skip|retry};
 * a picture card in its line {@code POST /<reels|projects>/<id>/images/<card>/queue}, its waiting picture
 * {@code …/use-picture} and {@code …/get-again}; a video's missing pictures {@code POST /reels/<id>/queue-missing}.
 */
public final class QueueRoutes {
    private static QueueService lines;
    private static CardQueueService cards;
    private static VoiceJobs voices;

    /** app.Main calls this before anything runs. */
    public static void use(QueueService lines, CardQueueService cards) {
        QueueRoutes.lines = lines;
        QueueRoutes.cards = cards;
        QueueRoutes.voices = new VoiceJobs(lines);
    }

    static Response route(Request q) {
        List<String> p = q.parts();
        boolean post = q.method().equals("POST");
        if (p.size() == 1 && p.get(0).equals("queues") && q.method().equals("GET")) return lines.list();
        if (p.size() == 3 && p.get(0).equals("queues") && post && List.of("pause", "resume").contains(p.get(2))) return lines.pause(p.get(1), p.get(2).equals("pause"));
        if (p.size() == 4 && p.get(0).equals("queues") && p.get(1).equals("jobs") && post) return lines.act(p.get(2), p.get(3));
        if (p.size() == 3 && p.get(0).equals("reels") && p.get(2).equals("queue-missing") && post) return cards.queueMissing(p.get(1));
        // (2027-01-01) Make all voices: the plan, Start, Pause, Resume, Cancel and how it goes
        if (p.size() == 4 && p.get(0).equals("reels") && p.get(2).equals("voices")) {
            String rid = p.get(1);
            if (!post && p.get(3).equals("plan")) return VoiceJobs.plan(rid);
            if (!post && p.get(3).equals("progress")) return voices.progress(rid);
            if (post) return switch (p.get(3)) {
                case "queue" -> voices.queue(rid);
                case "pause" -> voices.pause(rid, true);
                case "resume" -> voices.pause(rid, false);
                case "cancel" -> voices.cancel(rid);
                default -> null;
            };
        }
        // (2027-01-01) a connection's limits, as he set them (the Limits box)
        if (p.size() == 2 && p.get(0).equals("limits")) {
            String conn = p.get(1);
            Map<String, Object> e = Models.entry(conn);
            if (e == null) return Response.err(404, "No such connection.");
            if (!Util.truthy(e, "online")) return Response.err(400, "Models on this Mac have no limits: they take turns.");
            if (q.method().equals("GET")) return Response.ok(Limits.view(conn, e));
            if (q.method().equals("DELETE")) { Limits.reset(conn); return Response.ok(Limits.view(conn, e)); }
            if (post) { String bad = Limits.save(conn, q.body() == null ? Map.of() : q.body()); if (bad != null) return Response.err(400, bad); return Response.ok(Limits.view(conn, e)); }
        }
        // the tests' made-up clock moves on (only when the studio runs with it)
        if (p.size() == 2 && p.get(0).equals("test") && p.get(1).equals("clock") && post && Clock.fake()) {
            Clock.advance((long) Util.num(q.body(), "ms"));
            return Response.ok(Util.obj("now_ms", Clock.now()));
        }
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
