package pixelstudios.ai.api;

import pixelstudios.http.Response;
import java.util.Map;

/** Accuracy score. Called outside the lock. */
public interface ScoreService {
    /** Scores one item of the Catalog. kind: images | audio | videos; body: {via, output?}. */
    Response score(String kind, String id, Map<String, Object> body);

    /** (2026-12-17) One score of an item: body {invalid: true|false} leaves it out of (or back in) the item's accuracy;
     *  remove drops it. key: the score's id, or (older scores) its time. */
    Response change(String kind, String id, String key, Map<String, Object> body, boolean remove);
}
