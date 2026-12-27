package pixelstudios.addons.autopilot.web;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.api.AutopilotService;
import pixelstudios.addons.autopilot.api.ChatService;
import pixelstudios.addons.autopilot.api.ProviderService;
import pixelstudios.addons.autopilot.dao.AutopilotData;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot's routes (/api/autopilot/…), 2026-12-08. The owner's providers and keys (Connections → AI agents), the
 * jobs, permissions and caps (the Auto-pilot page's side panel), usage, and the chats. Keys go in and never come out.
 */
public final class AutopilotRoutes {
    private final AutopilotService autopilot;
    private final ProviderService providers;
    private final ChatService chats;

    public AutopilotRoutes(AutopilotService autopilot, ProviderService providers, ChatService chats) {
        this.autopilot = autopilot;
        this.providers = providers;
        this.chats = chats;
    }

    /** The reply, or null when the request isn't one of Auto-pilot's. */
    public Response route(Request q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("autopilot")) return null;
        try {
            // asking a provider (its model list, a Test) waits on the network: outside the lock, so chats keep going
            if (p.size() == 4 && p.get(1).equals("providers") && q.method().equals("POST") && List.of("models", "test").contains(p.get(3)))
                return providers.ask(p.get(2), p.get(3), q.body());
            synchronized (AutopilotData.LOCK) { return routeLocked(q, p); }
        } catch (IllegalArgumentException e) { return Response.err(400, e.getMessage()); }
        catch (IllegalStateException e) { return Response.err(409, e.getMessage()); }
        catch (IOException e) { return Response.err(500, e.getMessage()); }
    }

    private Response routeLocked(Request q, List<String> p) throws IOException {
        String m = q.method();
        Map<String, Object> b = q.body();
        if (p.size() == 1 && m.equals("GET")) return autopilot.state();
        String what = p.get(1);
        if (what.equals("providers")) return providers(q, p, b);
        if (what.equals("settings") && p.size() == 2 && m.equals("POST")) return autopilot.saveSettings(b);
        if (what.equals("usage") && p.size() == 2 && m.equals("GET")) return autopilot.usage();
        if (what.equals("jobs") && p.size() == 2 && m.equals("GET")) return autopilot.jobs("1".equals(q.query().get(AutopilotKeys.RUNNER)));
        if (what.equals("chats")) return chats(q, p, b);
        return Response.err(404, "No route " + m + " /api/" + String.join("/", p));
    }

    // ------------------------------------------------------------ providers
    private Response providers(Request q, List<String> p, Map<String, Object> b) {
        String m = q.method();
        if (p.size() == 2 && m.equals("POST")) return providers.save(b);
        if (p.size() < 3) return Response.err(404, "No such route");
        String id = p.get(2);
        if (!providers.has(id)) return Response.err(404, "No provider " + id);
        if (p.size() == 3 && m.equals("DELETE")) return providers.delete(id);
        if (p.size() == 4 && p.get(3).equals("key") && m.equals("POST")) return providers.key(id, b);
        if (p.size() == 4 && p.get(3).equals("notes") && m.equals("POST")) return providers.notes(id, b);
        return Response.err(404, "No such route");
    }

    // ------------------------------------------------------------ chats
    private Response chats(Request q, List<String> p, Map<String, Object> b) throws IOException {
        String m = q.method();
        if (p.size() == 2 && m.equals("GET")) return chats.search(Util.cut(String.valueOf(q.query().getOrDefault(Keys.Q, "")), 200));
        if (p.size() == 2 && m.equals("POST")) return chats.create(Util.str(b, Keys.TEXT));
        String id = p.get(2);
        boolean job = p.size() == 5 && p.get(3).equals("jobs") && m.equals("POST");
        if (job ? !chats.asks(id) : !chats.open(id)) return Response.err(404, "No chat " + id);
        if (job) return chats.pageJob(id, p.get(4), b);
        if (p.size() == 3 && m.equals("GET")) return chats.get(id, (long) parse(q.query().get(Keys.SINCE)));
        if (p.size() == 3 && m.equals("DELETE")) return chats.delete(id);
        if (p.size() == 4) switch (p.get(3)) {
            case "message" -> { return chats.message(id, b); }
            case "stop" -> { return chats.stop(id, b); }
            case "continue" -> { return chats.resume(id, b); }
            case "answer" -> { return chats.answer(id, b); }
            case "pin" -> { return chats.pin(id, b); }
            case "rename" -> { return chats.rename(id, b); }
            case "revert" -> { return chats.revert(id, b); }
            case "undo" -> { return chats.undo(id, b); }
            default -> { /* below */ }
        }
        return Response.err(404, "No such route");
    }

    private static double parse(String s) { try { return s == null ? 0 : Double.parseDouble(s); } catch (NumberFormatException e) { return 0; } }
}
