package pixelstudios.addons.autopilot.api;

import pixelstudios.http.Response;
import java.io.IOException;
import java.util.Map;

/**
 * Auto-pilot's workflows (2026-12-19), as the page and Auto-pilot's workflow tools ask for them: saved chains of steps, each
 * step an Auto-pilot chat, and their runs. Off until the owner turns Workflows on (Site Settings → Auto-pilot).
 */
public interface WorkflowService {
    /** Every workflow, light (with its alerts' counts and its last run), and whether Workflows are on. */
    Response list();

    /** One workflow, its alerts and its runs. */
    Response get(String id);

    /** A new workflow (name, description, tags; or from: a workflow to copy). */
    Response create(Map<String, Object> body);

    /** Changes a workflow (any of name, description, tags, inputs, nodes, links). */
    Response save(String id, Map<String, Object> body);

    Response delete(String id) throws IOException;

    /** Starts a run (refused while a must-fix alert is left). */
    Response run(String id, Map<String, Object> body);

    /** The runs (of one workflow, or all for ""), newest first. */
    Response runs(String workflowId);

    /** One run, with its steps' chats. */
    Response getRun(String runId);

    /** Every step's messages and actions of a run in one timeline. */
    Response combined(String runId);

    Response stopRun(String runId);

    /** The owner's OK for a step that waits before it starts. */
    Response approve(String runId, Map<String, Object> body);

    /** A workflow or run that isn't there: the routes answer 404. */
    final class NotFound extends RuntimeException {
        private static final long serialVersionUID = 1L;
        public NotFound(String m) { super(m); }
    }
}
