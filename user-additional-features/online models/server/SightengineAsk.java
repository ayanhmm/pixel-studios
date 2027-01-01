package pixelstudios.addons.onlinemodels;

import pixelstudios.ai.ModelRole;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Map;

/**
 * Sightengine's image quality check (2027-01-01), sightengine.com/docs: POST /1.0/check.json, models=quality, with api_user (a
 * field he types) and api_secret (the key), the picture as "media" → quality.score from 0 to 1, given as a score of 0-100.
 * Only pictures: it can't judge a video, a sound or words.
 */
final class SightengineAsk {
    private SightengineAsk() {}

    static Answer ask(Asked q) throws InterruptedException {
        if (q.role() != ModelRole.SCORE) return Answer.no(400, q.name() + " can't do that.");
        Map<String, Object> ask = q.ask();
        if (!Util.str(ask, pixelstudios.util.Keys.MIME).startsWith("image/")) return Answer.no(400, "Sightengine only scores pictures.");
        String b64 = Judge.base64(ask);
        if (b64.isEmpty()) return Answer.no(400, "Sightengine got no picture to score.");
        String user = q.field("api_user");
        if (user.isEmpty()) return Answer.no(400, "Sightengine needs your API user: open the card's Settings and paste it.");
        Multipart m = new Multipart().field("models", "quality").field("api_user", user).field("api_secret", q.key())
                .file("media", Path.of(Util.str(ask, pixelstudios.util.Keys.FILE)).getFileName().toString(), Util.str(ask, pixelstudios.util.Keys.MIME), Calls.unb64(b64));
        try {
            Net.Res r = Calls.post(q.address() + "/1.0/check.json", Map.of(), m.type(), m.bytes(), q.timeout());
            Map<String, Object> a = Calls.json(r);
            if (r.status() != 200 || !"success".equals(Util.str(a, "status"))) return q.refused(r);
            double score = Util.num(Util.map(a.get("quality")), "score");
            return Answer.made(((int) Math.round(score * 100) + "\nSightengine's picture quality score.").getBytes(StandardCharsets.UTF_8), "text/plain");
        } catch (Net.PubError e) {
            return q.unreachable(e);
        } catch (RuntimeException e) {
            return Answer.no(502, "Sightengine answered in a way the studio can't read.");
        }
    }
}
