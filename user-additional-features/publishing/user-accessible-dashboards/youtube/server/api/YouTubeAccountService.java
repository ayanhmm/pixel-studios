package pixelstudios.addons.publishing.youtube.api;

import pixelstudios.http.Response;
import java.util.Map;

/** The Google app all channels share, and starting a channel's sign-in. */
public interface YouTubeAccountService {
    /** Saves the app's client ID and secret. Under the lock. */
    Response saveClient(Map<String, Object> body);

    /** Google's sign-in address for a channel (accountId null = add a new one, called name). Under the lock. */
    Response signIn(String accountId, String name);
}
