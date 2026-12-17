package pixelstudios.videos.service;

import pixelstudios.util.Keys;
import pixelstudios.http.Response;
import pixelstudios.util.Util;
import pixelstudios.videos.Builds;
import pixelstudios.videos.Progress;
import pixelstudios.videos.api.BuildQueueService;

/** The build queue, as the page sees it; the queue itself is {@link Builds}. */
public final class BuildQueueServiceImpl implements BuildQueueService {
    @Override public Response list() { return Response.ok(Builds.line()); }

    @Override public Response forgetFailure(String rid) {
        Progress.forget(rid);
        return Response.ok(Util.obj(Keys.OK, true));
    }

    @Override public Response cancel(String rid) { return Builds.cancel(rid); }
}
