package pixelstudios.addons.onlinemodels;

import pixelstudios.ai.ModelRole;
import pixelstudios.util.Net;

/** Photoroom's Remove Background API (2027-01-01), docs.photoroom.com: POST /v1/segment, x-api-key, multipart image_file → a PNG. */
final class PhotoroomAsk {
    private PhotoroomAsk() {}

    static Answer ask(Asked q) throws InterruptedException {
        if (q.role() != ModelRole.CUTOUT) return Answer.no(400, q.name() + " can't do that.");
        String type = q.type() == null || !q.type().startsWith("image/") ? "image/png" : q.type();
        Multipart m = new Multipart().file("image_file", "picture." + type.substring(6), type, q.data());
        try {
            Net.Res r = Calls.post(q.address() + "/v1/segment", java.util.Map.of("x-api-key", q.key(), "Accept", "image/png"), m.type(), m.bytes(), q.timeout());
            return r.status() == 200 ? Answer.made(r.body(), "image/png") : q.refused(r);
        } catch (Net.PubError e) {
            return q.unreachable(e);
        }
    }
}
