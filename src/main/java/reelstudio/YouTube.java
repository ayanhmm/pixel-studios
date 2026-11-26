package reelstudio;

import java.util.Map;
import java.util.function.Consumer;

/** YouTube publishing. (Filled in by the next step.) */
final class YouTube {
    private YouTube() {}

    static Map<String, Object> upload(Map<String, Object> reel, Map<String, Object> details, Consumer<String> status) throws Net.PubError {
        throw new Net.PubError("YouTube publishing isn't built yet.");
    }

    static Map<String, Map<String, Object>> stats(Map<String, Map<String, Object>> recs) throws Net.PubError {
        throw new Net.PubError("YouTube stats aren't built yet.");
    }
}
