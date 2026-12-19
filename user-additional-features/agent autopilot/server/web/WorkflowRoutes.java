package pixelstudios.addons.autopilot.web;

import pixelstudios.addons.autopilot.api.WorkflowService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot's workflow routes (/api/autopilot/workflows/…), 2026-12-19: the Workflows cards, the editor, Run, and the
 * runs' history. The service takes Auto-pilot's lock itself (and reads the studio's guides outside it), so there's no
 * lock here.
 */
public final class WorkflowRoutes {
    private final WorkflowService workflows;

    public WorkflowRoutes(WorkflowService workflows) { this.workflows = workflows; }

    /** The reply, or null when the request isn't one of the workflows'. */
    public Response route(Request q) {
        List<String> p = q.parts();
        if (p.size() < 2 || !p.get(0).equals("autopilot") || !p.get(1).equals("workflows")) return null;
        try { return routeIn(q, p, q.method(), q.body()); }
        catch (WorkflowService.NotFound e) { return Response.err(404, e.getMessage()); }
        catch (IllegalArgumentException e) { return Response.err(400, e.getMessage()); }
        catch (IllegalStateException e) { return Response.err(409, e.getMessage()); }
        catch (IOException e) { return Response.err(500, e.getMessage()); }
    }

    private Response routeIn(Request q, List<String> p, String m, Map<String, Object> b) throws IOException {
        if (p.size() == 2 && m.equals("GET")) return workflows.list();
        if (p.size() == 2 && m.equals("POST")) return workflows.create(b);
        if (p.size() == 2) return noRoute(m, p);
        if (p.get(2).equals("runs")) return runs(q, p, m, b);
        String id = p.get(2);
        if (p.size() == 3) switch (m) {
            case "GET" -> { return workflows.get(id); }
            case "POST" -> { return workflows.save(id, b); }
            case "DELETE" -> { return workflows.delete(id); }
            default -> { }
        }
        if (p.size() == 4 && p.get(3).equals("run") && m.equals("POST")) return workflows.run(id, b);
        return noRoute(m, p);
    }

    private Response runs(Request q, List<String> p, String m, Map<String, Object> b) {
        if (p.size() == 3 && m.equals("GET")) return workflows.runs(q.query().getOrDefault("workflow", "").strip());
        if (p.size() < 4) return noRoute(m, p);
        String run = p.get(3);
        if (p.size() == 4 && m.equals("GET")) return workflows.getRun(run);
        if (p.size() == 5 && m.equals("GET") && p.get(4).equals("combined")) return workflows.combined(run);
        if (p.size() == 5 && m.equals("POST") && p.get(4).equals("stop")) return workflows.stopRun(run);
        if (p.size() == 5 && m.equals("POST") && p.get(4).equals("approve")) return workflows.approve(run, b);
        return noRoute(m, p);
    }

    private static Response noRoute(String m, List<String> p) { return Response.err(404, "No route " + m + " /api/" + String.join("/", p)); }
}
