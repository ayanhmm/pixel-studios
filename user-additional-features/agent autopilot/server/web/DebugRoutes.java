package pixelstudios.addons.autopilot.web;

import pixelstudios.addons.autopilot.chat.AutopilotDebug;
import pixelstudios.addons.autopilot.dao.AutopilotData;
import pixelstudios.addons.autopilot.service.AutopilotIssues;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

/**
 * (2026-12-21) Debugging and raising issues:
 * GET /api/autopilot/debug/chat?chat=… (a chat's id or words of its title), GET /api/autopilot/debug/run?run=… (a run's id,
 * or a workflow's id or name for its newest run): a digest of what happened and where it got stuck (AutopilotDebug).
 * GET /api/autopilot/issues: the issues raised. POST /api/autopilot/issues {title, details, source?}: raise one
 * (AutopilotIssues; sending it to the form waits on the network, so it runs outside Auto-pilot's lock).
 */
public final class DebugRoutes {
    /** The reply, or null when the request isn't one of these. */
    public Response route(Request q) {
        List<String> p = q.parts();
        if (p.size() < 2 || !p.get(0).equals("autopilot")) return null;
        String m = q.method();
        try {
            if (p.size() == 3 && p.get(1).equals("debug") && m.equals("GET")) {
                if (p.get(2).equals("chat")) {
                    String ref = Util.cut(q.query().getOrDefault("chat", "").strip(), 200);
                    if (ref.isEmpty()) return Response.err(400, "Say which chat: its id (ch-…) or words of its title.");
                    Map<String, Object> d;
                    synchronized (AutopilotData.LOCK) { d = AutopilotDebug.chat(ref); }
                    return d == null ? Response.err(404, "No chat matches “" + Util.cut(ref, 60) + "”.") : Response.ok(d);
                }
                if (p.get(2).equals("run")) {
                    String ref = Util.cut(q.query().getOrDefault("run", "").strip(), 200);
                    if (ref.isEmpty()) return Response.err(400, "Say which run: its id (run-…), or a workflow's id or name.");
                    Map<String, Object> d;
                    synchronized (AutopilotData.LOCK) { d = AutopilotDebug.run(ref); }
                    return d == null ? Response.err(404, "No workflow run matches “" + Util.cut(ref, 60) + "”.") : Response.ok(d);
                }
            }
            if (p.size() == 2 && p.get(1).equals("issues")) {
                if (m.equals("GET")) return Response.ok(Util.obj("issues", AutopilotIssues.list()));
                if (m.equals("POST")) return Response.ok(AutopilotIssues.raise(q.body()));
            }
        } catch (IllegalArgumentException e) { return Response.err(400, e.getMessage()); }
        return null;
    }
}
