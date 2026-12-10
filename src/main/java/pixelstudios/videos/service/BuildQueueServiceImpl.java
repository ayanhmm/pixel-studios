package pixelstudios.videos.service;

import pixelstudios.util.Keys;
import pixelstudios.http.Resp;
import pixelstudios.util.U;
import pixelstudios.videos.Builds;
import pixelstudios.videos.Progress;
import pixelstudios.videos.api.BuildQueueService;

/** The build queue, as the page sees it; the queue itself is {@link Builds}. */
public final class BuildQueueServiceImpl implements BuildQueueService {
    @Override public Resp list() { return Resp.ok(Builds.line()); }

    @Override public Resp forgetFailure(String rid) {
        Progress.forget(rid);
        return Resp.ok(U.obj(Keys.OK, true));
    }

    @Override public Resp cancel(String rid) { return Builds.cancel(rid); }
}
