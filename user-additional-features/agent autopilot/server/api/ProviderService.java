package pixelstudios.addons.autopilot.api;

import pixelstudios.http.Resp;
import java.util.Map;

/** The owner's AI providers (Connections → AI agents). Keys go in and never come out. */
public interface ProviderService {
    /** Adds or changes a provider. */
    Resp save(Map<String, Object> body);

    /** Whether there is a provider with this id. */
    boolean has(String id);

    /** Removes a provider and its keys. */
    Resp delete(String id);

    /** Saves, adds or removes a provider's key. */
    Resp key(String id, Map<String, Object> body);

    /** Asks the provider itself: what = "models" (its list) or "test" (a tiny request). It waits on the network, so
     *  it is called without the lock. */
    Resp ask(String id, String what, Map<String, Object> body);
}
