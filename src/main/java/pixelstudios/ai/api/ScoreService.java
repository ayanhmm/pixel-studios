package pixelstudios.ai.api;

import pixelstudios.http.Response;
import java.util.Map;

/** Accuracy score. Called outside the lock. */
public interface ScoreService {
    /** Scores one item of the Catalog. kind: images | audio | videos; body: {via, output?}. */
    Response score(String kind, String id, Map<String, Object> body);
}
