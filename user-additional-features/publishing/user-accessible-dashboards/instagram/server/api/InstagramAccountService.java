package pixelstudios.addons.publishing.instagram.api;

import pixelstudios.http.Resp;
import java.util.Map;

/** Adding or changing an Instagram account (a user ID and a token). */
public interface InstagramAccountService {
    /** id: the account to change, or null to add one. It is then tested with Instagram. Call outside the lock. */
    Resp save(String id, Map<String, Object> body);
}
