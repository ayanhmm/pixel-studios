package pixelstudios.addons.publishing.api;

import pixelstudios.http.Resp;
import java.util.Map;

/** Uploading a video to one platform account in the background. */
public interface UploadService {
    /** Checks, then starts the upload in the background. Call under the lock. */
    Resp start(Map<String, Object> reel, String platform, String accountId);
}
