package pixelstudios.web;

import pixelstudios.util.Log;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.store.ReadCounter;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** The one way a request reaches the API: the rate limit, input checks, timing, and the same reply when something goes wrong. */
public final class RequestExecutor {
    private RequestExecutor() {}

    /** A check of a request before it is answered: null lets it through, a reply refuses it. */
    @FunctionalInterface
    public interface Check {
        Response check(Request q) throws IOException;
    }

    private static final List<Check> CHECKS = new CopyOnWriteArrayList<>();
    /** A request that takes longer than this is noted in the log. */
    private static final long SLOW_MS = 30_000;

    public static void addCheck(Check check) { CHECKS.add(check); }

    /** Made at the first request, when the config files have been read. */
    private static final class Limits {
        static final RateLimit PER_MINUTE = RateLimit.fromConfig();
    }

    /** Answers a request from the browser; a failure becomes a 500 reply with its message, and is logged. */
    static Response run(Request q, String caller) {
        Response counted = ReadCounts.route(q);
        if (counted != null) return counted;
        Response tooMany = Limits.PER_MINUTE.check(caller, q);
        if (tooMany != null) return tooMany;
        long started = System.nanoTime(), readBefore = ReadCounter.soFar();
        try {
            return call(q);
        } catch (pixelstudios.util.StorageException.Changed e) {   // (2027-01-02) saved from an older version: nothing was saved
            return Response.err(409, String.valueOf(e.getMessage()));
        } catch (Exception e) {
            Log.warn(name(q) + " failed after " + since(started) + " ms", e);
            return Response.err(500, String.valueOf(e.getMessage()));
        } finally {
            ReadCounts.note(readBefore);
            long ms = since(started);
            if (ms > SLOW_MS) Log.info(name(q) + " took " + ms + " ms");
        }
    }

    /** The same checks and routes, for a request made inside the studio (an add-on's): a failure is thrown to the caller. */
    public static Response call(Request q) throws IOException {
        for (Check c : CHECKS) {
            Response refused = c.check(q);
            if (refused != null) return refused;
        }
        return Api.handle(q);
    }

    private static String name(Request q) { return q.method() + " /api/" + String.join("/", q.parts()); }

    private static long since(long started) { return (System.nanoTime() - started) / 1_000_000; }
}
