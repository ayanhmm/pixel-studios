package pixelstudios.addons.devtests.api;

import pixelstudios.http.Response;
import java.nio.file.Path;
import java.util.Map;

/** What was seen when a case was followed: pass, fail or blocked, with one line of why. The caller has checked that the case exists. */
public interface TestResultService {
    /** {result: pass | fail | blocked, reason?, by?}: reason is needed unless it passed. */
    Response save(String caseId, Map<String, Object> body);
    Response delete(String caseId, String runId);
    /** A PNG or JPEG of what was seen. */
    Response setScreenshot(String caseId, String runId, Path picture);
    /** {data: "data:image/…"}. */
    Response screenshot(String caseId, String runId);
}
