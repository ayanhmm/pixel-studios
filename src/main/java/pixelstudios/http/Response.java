package pixelstudios.http;

import pixelstudios.util.Keys;
import pixelstudios.util.Net;
import pixelstudios.util.Util;

/** What a route answers: the status and the body sent back as JSON. */
public record Response(int status, Object body) {
    public static Response ok(Object b) { return new Response(200, b); }
    public static Response err(int s, String m) { return new Response(s, Util.obj(Keys.ERROR, m)); }

    /** (code review 2026-12-02 #35) The answer when bringing something in from a site fails: the site out of reach (502),
     *  a wrong request (400), the save itself (502), or the studio stopping (500). */
    public static Response saveFailed(Exception e, String site) {
        if (e instanceof Net.PubError) return Response.err(502, "Couldn't reach " + site + ": " + e.getMessage());
        if (e instanceof IllegalArgumentException) return Response.err(400, e.getMessage());
        if (e instanceof InterruptedException) { Thread.currentThread().interrupt(); return Response.err(500, "Interrupted"); }
        return Response.err(502, "Couldn't save it: " + e.getMessage());
    }
}
