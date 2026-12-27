package pixelstudios.addons.autopilot.api;

import pixelstudios.http.Response;
import java.util.Map;

/** The owner's AI providers (Connections → AI agents). Keys go in and never come out. */
public interface ProviderService {
    /** Adds or changes a provider. */
    Response save(Map<String, Object> body);

    /** Whether there is a provider with this id. */
    boolean has(String id);

    /** Removes a provider and its keys. */
    Response delete(String id);

    /** Saves, adds or removes a provider's key. */
    Response key(String id, Map<String, Object> body);

    /** Keeps the owner's usage notes on a provider: {usage_notes: text}, or null for the built-in ones back. */
    Response notes(String id, Map<String, Object> body);

    /** Asks the provider itself: what = "models" (its list) or "test" (a tiny request). It waits on the network, so
     *  it is called without the lock. */
    Response ask(String id, String what, Map<String, Object> body);
}
