package pixelstudios.addons.publishing.api;

import pixelstudios.http.Response;
import java.time.OffsetDateTime;
import java.util.Map;

/**
 * Scheduled posting. A post record may hold {@code schedule: {at, mode}}. mode "studio": the studio starts the upload at
 * that time (it must be running then; a post more than 15 minutes late is never sent, it's marked missed instead, because
 * posting is public). mode "youtube" (a platform that can, YouTube): the video is uploaded now as private with the
 * platform's own publish time, so it's made public then even when this Mac is off. The clock is the studio's
 * (connections.Posts), which also marks a due post failed when this add-on isn't there.
 */
public interface ScheduleService {
    /** POST /reels/&lt;id&gt;/publish/&lt;platform&gt;/&lt;account&gt;/schedule {at, mode?} or {cancel: true}. Under the lock. */
    Response schedule(Map<String, Object> reel, String platform, String account, Map<String, Object> body);

    /** A studio-scheduled post is due: start it, or mark it missed (the studio was closed then). Under the lock. */
    void postDue(Map<String, Object> reel, String platform, String accountId, OffsetDateTime at, double now);
}
