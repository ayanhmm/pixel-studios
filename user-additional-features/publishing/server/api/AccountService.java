package pixelstudios.addons.publishing.api;

import pixelstudios.http.Response;
import java.util.Map;

/** What every platform's accounts share: test, remove, rename, and which projects an account is linked to.
 *  (Adding and connecting are each platform's own.) */
public interface AccountService {
    /** Asks the platform whether the sign-in works. Call outside the lock. */
    Response test(String platform, String id);

    /** Remove an account (YouTube: revoke the sign-in at Google first). Call outside the lock. */
    Response remove(String platform, String id);

    /** Rename it (no network). */
    Response rename(String platform, String id, Map<String, Object> body);

    /** A new account is linked to every project that isn't linked to any account of that platform yet. Call under the lock. */
    void linkToUnlinkedProjects(String platform, String id);

    /** Remove an account from every project's links. Call under the lock. */
    void unlinkEverywhere(String platform, String id);
}
