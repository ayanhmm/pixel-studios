package pixelstudios.videos.service;

import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.videos.FinishedChecks;
import pixelstudios.videos.api.FinishedCheckService;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** The finished-video checks, as the page and Auto-pilot see them; the checks themselves are {@link FinishedChecks}. */
public final class FinishedCheckServiceImpl implements FinishedCheckService {
    @Override public Response get(String rid) {
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            return reel == null ? Response.err(404, "Reel not found") : Response.ok(FinishedChecks.get(reel));
        }
    }

    @Override public Response run(String rid, boolean wait) {
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return Response.err(404, "Reel not found");
            String why = FinishedChecks.why(reel);
            if (why != null) return Response.err(409, why);
        }
        if (!wait) { Util.daemon(() -> FinishedChecks.run(rid)); return Response.ok(Util.obj(Keys.STATE, "running")); }
        Map<String, Object> r = FinishedChecks.run(rid);
        if (r == null) return Response.err(409, "The video isn't compiled yet: Compile it first.");
        return get(rid);
    }

    @Override public Response frames(String rid, List<Double> at, int height) {
        if (at.isEmpty() || at.size() > 6) return Response.err(400, "at must give 1 to 6 moments (seconds, comma-separated).");
        if (at.stream().anyMatch(t -> !Double.isFinite(t) || t < 0)) return Response.err(400, "at must be seconds from the start (0 or more).");
        if (height < 90 || height > 720) return Response.err(400, "height must be 90–720.");
        height -= height % 2;   // JPEG's colour halves need an even height
        Path fin;
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return Response.err(404, "Reel not found");
            fin = FinishedChecks.finalFile(reel);
            if (fin == null) return Response.err(409, "The video isn't compiled yet: Compile it first.");
        }
        try { return Response.ok(FinishedChecks.frames(fin, at, height)); }
        catch (IOException e) { return Response.err(500, e.getMessage()); }
    }
}
