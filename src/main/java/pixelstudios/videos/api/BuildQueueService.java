package pixelstudios.videos.api;

import pixelstudios.http.Resp;

/** The build queue, as the page sees it. Called outside Store.LOCK: it is answered while a build runs. */
public interface BuildQueueService {
    /** The jobs in line, the one building, and the builds that failed. */
    Resp list();

    /** A failed build is no longer listed. */
    Resp forgetFailure(String rid);

    /** Cancels a video's build (waiting: taken out of line; building: stopped, the old video kept). */
    Resp cancel(String rid);
}
