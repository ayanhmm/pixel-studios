package pixelstudios.web;

import pixelstudios.config.Config;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * How often one caller may ask, counted per minute: all requests, and a lower number for heavy work (building a video,
 * generating with AI, removing a background). The numbers are in server.json (requestsPerMinute,
 * heavyRequestsPerMinute; 0 = no limit) and are far above what one person's browser does.
 */
final class RateLimit {
    private static final long MINUTE_MS = 60_000;
    /** A POST whose address ends in one of these is heavy work. */
    private static final List<String> HEAVY = List.of("build", "generate", "cutout", "render");

    private final long most, mostHeavy;
    /** For each count: when its minute began, and how many requests it has had. */
    private final Map<String, long[]> minutes = new HashMap<>();

    private RateLimit(long most, long mostHeavy) {
        this.most = most;
        this.mostHeavy = mostHeavy;
    }

    static RateLimit fromConfig() { return new RateLimit(number("requestsPerMinute", 100_000), number("heavyRequestsPerMinute", 10_000)); }

    private static long number(String name, long missing) {
        String v = Config.get(name);
        return v.isEmpty() ? missing : Long.parseLong(v);
    }

    /** Null lets the request through; else the refusal to send back. */
    synchronized Response check(String caller, Request q) {
        long now = System.nanoTime() / 1_000_000;
        if (minutes.size() > 1000) minutes.values().removeIf(m -> now - m[0] >= MINUTE_MS);
        if (isHeavy(q) && over("heavy " + caller, mostHeavy, now)) return refusal(mostHeavy, "builds and generations");
        if (over(caller, most, now)) return refusal(most, "requests");
        return null;
    }

    private static boolean isHeavy(Request q) {
        return q.method().equals("POST") && !q.parts().isEmpty() && HEAVY.contains(q.parts().get(q.parts().size() - 1));
    }

    private boolean over(String key, long limit, long now) {
        if (limit == 0) return false;
        long[] m = minutes.get(key);
        if (m == null || now - m[0] >= MINUTE_MS) minutes.put(key, m = new long[] {now, 0});
        return ++m[1] > limit;
    }

    private static Response refusal(long limit, String what) {
        return Response.err(429, "Too many " + what + " in one minute (the limit is " + limit + "). Wait a minute and try again.");
    }
}
