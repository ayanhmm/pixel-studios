package pixelstudios.web;

import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.store.ReadCounter;
import pixelstudios.util.Util;

/**
 * For the tests only: how many files the last request read. Off unless the studio was started with
 * PIXEL_STUDIOS_COUNT_READS=1, and then asked with GET /api/test/reads.
 */
final class ReadCounts {
    private ReadCounts() {}

    private static final boolean ON = "1".equals(System.getenv("PIXEL_STUDIOS_COUNT_READS"));
    private static volatile long last;

    /** The answer to GET /api/test/reads, or null for any other request. */
    static Response route(Request q) { return ON && q.is("GET", "test", "reads") ? Response.ok(Util.obj("reads", last)) : null; }

    /** Notes what a request read, given {@link ReadCounter#soFar} from before it. */
    static void note(long before) { if (ON) last = ReadCounter.soFar() - before; }
}
