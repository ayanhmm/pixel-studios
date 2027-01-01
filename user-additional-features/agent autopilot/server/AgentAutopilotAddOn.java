package pixelstudios.addons.autopilot;

import pixelstudios.addons.autopilot.api.AgentGuideService;
import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.api.ScriptInboxService;
import pixelstudios.addons.autopilot.chat.AutopilotChat;
import pixelstudios.addons.autopilot.chat.AutopilotPageJobs;
import pixelstudios.addons.autopilot.chat.AutopilotPageRunner;
import pixelstudios.addons.autopilot.service.AgentGuideServiceImpl;
import pixelstudios.addons.autopilot.service.AutopilotServiceImpl;
import pixelstudios.addons.autopilot.service.ChatServiceImpl;
import pixelstudios.addons.autopilot.service.ProviderServiceImpl;
import pixelstudios.addons.autopilot.service.ScriptInboxServiceImpl;
import pixelstudios.addons.autopilot.service.WorkflowServiceImpl;
import pixelstudios.addons.autopilot.web.AgentScriptRoutes;
import pixelstudios.addons.autopilot.web.AutopilotRoutes;
import pixelstudios.addons.autopilot.web.DebugRoutes;
import pixelstudios.addons.autopilot.web.WorkflowRoutes;
import pixelstudios.addons.AddOns;
import pixelstudios.addons.autopilot.dao.AutopilotData;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.util.Util;
import java.util.Map;

/** The agent autopilot add-on: the agents' guide, and the script inbox agents hand scripts into. */
public final class AgentAutopilotAddOn implements AddOns.Server {
    private final AgentGuideService guide = new AgentGuideServiceImpl();
    private final ScriptInboxService inbox = new ScriptInboxServiceImpl();
    private final AgentScriptRoutes scriptRoutes = new AgentScriptRoutes(inbox);
    private final AutopilotRoutes autopilotRoutes = new AutopilotRoutes(new AutopilotServiceImpl(), new ProviderServiceImpl(), new ChatServiceImpl());
    private final WorkflowRoutes workflowRoutes = new WorkflowRoutes(new WorkflowServiceImpl());   // (2026-12-19) Auto-pilot's workflows
    private final DebugRoutes debugRoutes = new DebugRoutes();   // (2026-12-21) debugging chats and runs, raising issues

    @Override public Response route(Request q) throws Exception {
        if (q.is("GET", "docs", "agents")) return Response.ok(guide.text());
        if (q.is("GET", "docs", "agents", "steps")) return Response.ok(guide.steps());   // (2026-12-17) building a video step by step
        if (q.method().equals("GET") && q.parts().size() == 4 && q.parts().subList(0, 3).equals(java.util.List.of("docs", "agents", "steps"))) {
            Map<String, Object> s = guide.step(q.parts().get(3), q.query().getOrDefault("video", "").strip(), q.query().getOrDefault("project", "").strip());
            return s == null ? Response.err(404, "No step " + Util.cut(q.parts().get(3), 40) + ": setup, audio, scenes or check.") : Response.ok(s);
        }
        Response wf = workflowRoutes.route(q);   // before Auto-pilot's own routes: the workflows take their lock themselves
        if (wf != null) return wf;
        Response dbg = debugRoutes.route(q);   // takes Auto-pilot's lock only to read; sending an issue waits outside it
        if (dbg != null) return dbg;
        Response ap = autopilotRoutes.route(q);   // (2026-12-08) Auto-pilot: chats with an AI model the owner connects
        if (ap != null) return ap;
        return scriptRoutes.route(q);
    }

    /** Auto-pilot's worker starts with the studio (a chat that was working when it stopped is marked stopped). */
    @Override public void start() { AutopilotData.moveOldKeys(); AutopilotChat.start(); if (!AutopilotPageJobs.waitingJobs().isEmpty()) AutopilotPageRunner.wake(); }

    /** How many scripts wait for review (the left menu's count). */
    @Override public Map<String, Object> config() { return Util.obj(AutopilotKeys.AGENT_SCRIPTS, (long) inbox.count()); }
}
