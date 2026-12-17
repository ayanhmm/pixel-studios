package pixelstudios.addons.autopilot.web;

import pixelstudios.addons.autopilot.api.ScriptInboxService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/** The script inbox's routes (/api/agent-scripts…). */
public final class AgentScriptRoutes {
    private final ScriptInboxService scripts;

    public AgentScriptRoutes(ScriptInboxService scripts) { this.scripts = scripts; }

    /** The reply, or null when the request isn't one of the inbox's. */
    public Response route(Request q) throws IOException {
        if (q.parts().isEmpty() || !q.parts().get(0).equals("agent-scripts")) return null;
        synchronized (Store.LOCK) { return routeLocked(q); }
    }

    private Response routeLocked(Request q) throws IOException {
        List<String> p = q.parts();
        String m = q.method();
        Map<String, Object> body = q.body();
        if (p.size() == 1 && m.equals("GET")) return scripts.list();
        if (p.size() == 1 && m.equals("POST")) return scripts.handIn(body);   // an agent hands in a script through the API
        if (p.size() == 2 && m.equals("POST") && p.get(1).equals("refresh")) return scripts.list();   // the owner's Refresh button: look again
        if (p.size() < 2) return null;
        String name = p.get(1);
        if (!scripts.has(name)) return Response.err(404, "That script isn't in the inbox any more.");
        if (p.size() == 2 && m.equals("GET")) return scripts.get(name);
        if (p.size() == 2 && m.equals("POST")) return scripts.change(name, body);   // the owner's changes, kept in the same file
        if (p.size() == 2 && m.equals("DELETE")) return scripts.discard(name);   // set aside, not deleted
        if (p.size() == 3 && p.get(2).equals("create") && m.equals("POST")) return scripts.create(name, body);
        return null;
    }
}
