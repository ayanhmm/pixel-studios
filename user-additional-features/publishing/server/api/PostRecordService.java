package pixelstudios.addons.publishing.api;

import pixelstudios.http.Response;
import java.util.Map;

/** A video's post record for one account. All under the lock. */
public interface PostRecordService {
    /** Upload now (makes the record only if it goes ahead). */
    Response upload(Map<String, Object> reel, String platform, String account);

    /** The video's own text and settings for this account. */
    Response edit(Map<String, Object> reel, String platform, String account, Map<String, Object> body);

    /** Forget the post: deleted on the platform, so it can be posted again. */
    Response forget(Map<String, Object> reel, String platform, String account);
}
