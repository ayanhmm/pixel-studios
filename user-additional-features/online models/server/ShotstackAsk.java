package pixelstudios.addons.onlinemodels;

import pixelstudios.ai.ModelRole;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.util.Map;

/**
 * Shotstack's Edit API (2027-01-01), shotstack.io/docs/api: POST /edit/{stage|v1}/render {timeline, output} with x-api-key →
 * response.id; GET /edit/…/render/{id} until status done → response.url. The model picked is "stage" (its free sandbox, with a
 * watermark) or "v1". It renders Shotstack's own JSON, typed on the card's Make tab, not the studio's HTML scenes.
 */
final class ShotstackAsk {
    private ShotstackAsk() {}

    static Answer ask(Asked q) throws InterruptedException {
        if (q.role() != ModelRole.RENDER) return Answer.no(400, q.name() + " can't do that.");
        Map<String, Object> ask = q.ask();
        if (!(ask.get("json") instanceof Map<?, ?> edit)) return Answer.no(400, "Shotstack renders its own JSON edits, not the studio's scenes: use the card's Make tab.");
        Map<String, String> h = Map.of("x-api-key", q.key());
        String base = q.address() + "/edit/" + (q.model().equals("v1") ? "v1" : "stage");
        try {
            Net.Res r = Calls.postJson(base + "/render", h, edit, q.timeout());
            if (r.status() != 200 && r.status() != 201) return q.refused(r);
            String id = Util.str(Util.map(Calls.json(r).get("response")), "id");
            if (!id.matches("[0-9a-f-]{8,64}")) return Answer.no(502, "Shotstack answered without a render.");
            long since = System.currentTimeMillis();
            while (true) {
                Net.Res s = Calls.get(base + "/render/" + id, h, q.timeout());
                if (s.status() != 200) return q.refused(s);
                Map<String, Object> st = Util.map(Calls.json(s).get("response"));
                String status = Util.str(st, "status");
                if (status.equals("done")) return Calls.fetch(q, Util.str(st, "url"), "video/mp4");
                if (status.equals("failed")) return Answer.no(502, "Shotstack couldn't render it: " + Util.cut(Util.str(st, "error"), 200));
                if (!Calls.waitMore(since, q.timeout())) return Answer.no(504, "Shotstack is still rendering: try again later.");
            }
        } catch (Net.PubError e) {
            return q.unreachable(e);
        } catch (RuntimeException e) {
            return Answer.no(502, "Shotstack answered in a way the studio can't read.");
        }
    }
}
