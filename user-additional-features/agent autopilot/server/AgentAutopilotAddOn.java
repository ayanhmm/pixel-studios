package pixelstudios.addons.autopilot;

import pixelstudios.addons.autopilot.api.AgentGuideService;
import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.api.ScriptInboxService;
import pixelstudios.addons.autopilot.chat.ApChat;
import pixelstudios.addons.autopilot.chat.ApPageJobs;
import pixelstudios.addons.autopilot.chat.ApPageRunner;
import pixelstudios.addons.autopilot.service.AgentGuideServiceImpl;
import pixelstudios.addons.autopilot.service.AutopilotServiceImpl;
import pixelstudios.addons.autopilot.service.ChatServiceImpl;
import pixelstudios.addons.autopilot.service.ProviderServiceImpl;
import pixelstudios.addons.autopilot.service.ScriptInboxServiceImpl;
import pixelstudios.addons.autopilot.web.AgentScriptRoutes;
import pixelstudios.addons.autopilot.web.AutopilotRoutes;
import pixelstudios.addons.AddOns;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.util.U;
import java.util.Map;

/** The agent autopilot add-on: the agents' guide, and the script inbox agents hand scripts into. */
public final class AgentAutopilotAddOn implements AddOns.Server {
    private final AgentGuideService guide = new AgentGuideServiceImpl();
    private final ScriptInboxService inbox = new ScriptInboxServiceImpl();
    private final AgentScriptRoutes scriptRoutes = new AgentScriptRoutes(inbox);
    private final AutopilotRoutes autopilotRoutes = new AutopilotRoutes(new AutopilotServiceImpl(), new ProviderServiceImpl(), new ChatServiceImpl());

    @Override public Resp route(Req q) throws Exception {
        if (q.is("GET", "docs", "agents")) return Resp.ok(guide.text());
        if (q.is("GET", "docs", "agents", "steps")) return Resp.ok(guide.steps());   // (2026-12-17) building a video step by step
        if (q.method().equals("GET") && q.parts().size() == 4 && q.parts().subList(0, 3).equals(java.util.List.of("docs", "agents", "steps"))) {
            Map<String, Object> s = guide.step(q.parts().get(3), q.query().getOrDefault("video", "").strip(), q.query().getOrDefault("project", "").strip());
            return s == null ? Resp.err(404, "No step " + U.cut(q.parts().get(3), 40) + ": setup, audio, scenes or check.") : Resp.ok(s);
        }
        Resp ap = autopilotRoutes.route(q);   // (2026-12-08) Auto-pilot: chats with an AI model the owner connects
        if (ap != null) return ap;
        return scriptRoutes.route(q);
    }

    /** Auto-pilot's worker starts with the studio (a chat that was working when it stopped is marked stopped). */
    @Override public void start() { ApChat.start(); if (!ApPageJobs.waitingJobs().isEmpty()) ApPageRunner.wake(); }

    /** How many scripts wait for review (the left menu's count). */
    @Override public Map<String, Object> config() { return U.obj(AutopilotKeys.AGENT_SCRIPTS, (long) inbox.count()); }
}
