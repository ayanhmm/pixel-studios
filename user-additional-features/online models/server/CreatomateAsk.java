package pixelstudios.addons.onlinemodels;

import pixelstudios.ai.ModelRole;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

/**
 * Creatomate's API (2027-01-01), creatomate.com/docs/api: POST /v2/renders with a Bearer token and his JSON (a template_id and
 * modifications, or a whole source) → a render; GET /v2/renders/{id} until status succeeded → url. Like Shotstack, it renders its
 * own JSON from the card's Make tab.
 */
final class CreatomateAsk {
    private CreatomateAsk() {}

    static Answer ask(Asked q) throws InterruptedException {
        if (q.role() != ModelRole.RENDER) return Answer.no(400, q.name() + " can't do that.");
        if (!(q.ask().get("json") instanceof Map<?, ?> edit)) return Answer.no(400, "Creatomate renders its own JSON, not the studio's scenes: use the card's Make tab.");
        Map<String, String> h = Map.of("Authorization", "Bearer " + q.key());
        try {
            Net.Res r = Calls.postJson(q.address() + "/v2/renders", h, edit, q.timeout());
            if (r.status() != 200 && r.status() != 201 && r.status() != 202) return q.refused(r);
            Object a = pixelstudios.util.Json.parse(new String(r.body(), java.nio.charset.StandardCharsets.UTF_8));
            Map<String, Object> first = a instanceof List<?> l && !l.isEmpty() ? Util.map(l.get(0)) : Util.map(a);
            String id = Util.str(first, "id");
            if (!id.matches("[0-9a-f-]{8,64}")) return Answer.no(502, "Creatomate answered without a render.");
            long since = System.currentTimeMillis();
            while (true) {
                Net.Res s = Calls.get(q.address() + "/v2/renders/" + id, h, q.timeout());
                if (s.status() != 200) return q.refused(s);
                Map<String, Object> st = Calls.json(s);
                String status = Util.str(st, "status");
                if (status.equals("succeeded")) return Calls.fetch(q, Util.str(st, "url"), "video/mp4");
                if (status.equals("failed")) return Answer.no(502, "Creatomate couldn't render it: " + Util.cut(Util.str(st, "error_message"), 200));
                if (!Calls.waitMore(since, q.timeout())) return Answer.no(504, "Creatomate is still rendering: try again later.");
            }
        } catch (Net.PubError e) {
            return q.unreachable(e);
        } catch (RuntimeException e) {
            return Answer.no(502, "Creatomate answered in a way the studio can't read.");
        }
    }
}
