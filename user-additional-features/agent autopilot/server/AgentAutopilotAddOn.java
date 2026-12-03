package pixelstudios;

import java.util.Map;

/** The agent autopilot add-on: the agents' guide, and the script inbox agents hand scripts into. */
public final class AgentAutopilotAddOn implements AddOns.Server {
    @Override public Api.Resp route(Api.Req q) throws Exception {
        if (q.is("GET", "docs", "agents")) return Api.Resp.ok(AgentGuide.text());
        if (q.parts().isEmpty() || !q.parts().get(0).equals("agent-scripts")) return null;
        synchronized (Store.LOCK) { return AgentScripts.route(q); }
    }

    /** How many scripts wait for review (the left menu's count). */
    @Override public Map<String, Object> config() { return U.obj("agent_scripts", (long) AgentScripts.count()); }
}
