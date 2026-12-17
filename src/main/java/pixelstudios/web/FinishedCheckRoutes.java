package pixelstudios.web;

import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.util.Keys;
import pixelstudios.videos.api.FinishedCheckService;
import java.util.ArrayList;
import java.util.List;

/** The checks of a compiled video that need no model. Runs outside Store.LOCK: ffmpeg reads the whole video. */
public final class FinishedCheckRoutes {
    private static FinishedCheckService service;

    /** app.Main calls this before anything runs. */
    public static void use(FinishedCheckService service) {
        FinishedCheckRoutes.service = service;
    }

    /** GET /reels/&lt;id&gt;/final-checks → what was found; POST (?wait=1) measures the compiled video now. */
    public static Response route(Request q) {
        List<String> p = q.parts();
        if (p.size() == 3 && p.get(0).equals("reels") && p.get(2).equals("final-frames") && q.method().equals("GET")) return frames(q, p.get(1));
        if (p.size() != 3 || !p.get(0).equals("reels") || !p.get(2).equals("final-checks")) return null;
        if (q.method().equals("GET")) return service.get(p.get(1));
        if (q.method().equals("POST")) return service.run(p.get(1), "1".equals(q.query().get(Keys.WAIT)));
        return null;
    }

    /** GET /reels/&lt;id&gt;/final-frames?at=1.5,4,9.2&amp;height=320 → pictures of the compiled video at those moments, side by side. */
    private static Response frames(Request q, String rid) {
        List<Double> at = new ArrayList<>();
        try { for (String s : String.valueOf(q.query().getOrDefault(Keys.AT, "")).split(",")) if (!s.isBlank()) at.add(Double.parseDouble(s.strip())); }
        catch (NumberFormatException e) { return Response.err(400, "at must be seconds, comma-separated."); }
        int h;
        try { h = Integer.parseInt(String.valueOf(q.query().getOrDefault(Keys.HEIGHT, "320"))); }
        catch (NumberFormatException e) { return Response.err(400, "height must be a number."); }
        return service.frames(rid, at, h);
    }
}
