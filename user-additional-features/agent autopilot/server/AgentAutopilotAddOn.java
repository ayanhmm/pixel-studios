package pixelstudios.addons.autopilot;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.addons.autopilot.chat.ApPageJobs;
import pixelstudios.addons.AddOns;
import pixelstudios.store.Store;
import pixelstudios.util.U;
import java.util.Map;

/** The agent autopilot add-on: the agents' guide, and the script inbox agents hand scripts into. */
public final class AgentAutopilotAddOn implements AddOns.Server {
    @Override public Resp route(Req q) throws Exception {
        if (q.is("GET", "docs", "agents")) return Resp.ok(AgentGuide.text());
        Resp ap = Autopilot.route(q);   // (2026-12-08) Auto-pilot: chats with an AI model the owner connects
        if (ap != null) return ap;
        if (q.parts().isEmpty() || !q.parts().get(0).equals("agent-scripts")) return null;
        synchronized (Store.LOCK) { return AgentScripts.route(q); }
    }

    /** Auto-pilot's worker starts with the studio (a chat that was working when it stopped is marked stopped). */
    @Override public void start() { ApChat.start(); if (!ApPageJobs.waitingJobs().isEmpty()) ApPageRunner.wake(); }

    /** How many scripts wait for review (the left menu's count). */
    @Override public Map<String, Object> config() { return U.obj(AutopilotKeys.AGENT_SCRIPTS, (long) AgentScripts.count()); }
}
