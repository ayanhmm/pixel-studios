package pixelstudios.web;

import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.util.SlowTools;
import pixelstudios.util.Util;

/**
 * (2026-12-24, owner) The tools that have run past their usual time and are waiting for the person's word:
 * {@code GET /slow-tools} lists them; {@code POST /slow-tools/<id>/keep} or {@code /stop} answers one. Outside the lock:
 * a stuck tool may be the one holding it.
 */
public final class SlowToolRoutes {
    private SlowToolRoutes() {}

    public static Response route(Request q) {
        var p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("slow-tools")) return null;
        if (q.is("GET", "slow-tools")) return Response.ok(Util.obj("tools", SlowTools.pending()));
        if (q.method().equals("POST") && p.size() == 3)
            return SlowTools.answer(p.get(1), p.get(2)) ? Response.ok(Util.obj("ok", true)) : Response.err(404, "That tool has already finished.");
        return null;
    }
}
