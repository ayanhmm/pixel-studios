package pixelstudios.addons.onlinemodels;

import pixelstudios.ai.ModelRole;
import pixelstudios.util.Keys;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * fal.ai's queue (2027-01-01), as fal.ai/docs describes it: POST queue.fal.run/{endpoint} with "Authorization: Key …" gives a
 * request's status_url and response_url; the studio looks at the status until COMPLETED, then reads the answer, and downloads
 * the video it names. Used for MiniMax H3 Max (and Turbo) videos, and Bria's and VEED's video background removal. fal needs a
 * video as an address it can open, so background removal takes a public https address.
 */
final class FalAsk {
    private FalAsk() {}

    static Answer ask(Asked q) throws InterruptedException {
        Map<String, String> h = Map.of("Authorization", "Key " + q.key());
        Map<String, Object> ask = q.ask(), body = new LinkedHashMap<>();
        String endpoint;
        if (q.role() == ModelRole.VIDEO_MAKER) {
            List<Object> refs = Util.list(ask.get("references"));
            String image = Util.str(ask, Keys.IMAGE);
            endpoint = q.model() + (!refs.isEmpty() ? "/reference-to-video" : !image.isEmpty() ? "/image-to-video" : "/text-to-video");
            body.put(Keys.PROMPT, Util.str(ask, Keys.PROMPT));
            double secs = Util.num(ask, "seconds");
            body.put("duration", secs <= 0 ? 5 : Math.max(0.92, Math.min(15, secs)));
            body.put("resolution", res(Util.str(ask, "resolution")));
            body.put("aspect_ratio", Util.str(ask, "aspect").equals("16:9") ? "16:9" : Util.str(ask, "aspect").equals("1:1") ? "1:1" : "9:16");
            body.put("generate_audio", Util.truthy(ask, "sound"));
            if (!refs.isEmpty()) body.put("reference_image_urls", refs);
            else if (!image.isEmpty()) body.put("image_url", image);
        } else if (q.role() == ModelRole.CUTOUT) {
            String video = Util.str(ask, "video_url");
            if (!video.startsWith("https://")) return Answer.no(400, q.company() + " takes a video at a public https address: paste one on the card's Make tab.");
            endpoint = q.model();
            body.put("video_url", video);
            if (endpoint.startsWith("veed/")) { body.put("output_codec", "vp9"); body.put("refine_foreground_edges", true); }
            else { body.put("background_color", "Transparent"); body.put("output_container_and_codec", "webm_vp9"); body.put("preserve_audio", true); }
        } else return Answer.no(400, q.name() + " can't do that.");
        try {
            Net.Res r = Calls.postJson(q.address() + "/" + endpoint, h, body, q.timeout());
            if (r.status() != 200 && r.status() != 201 && r.status() != 202) return q.refused(r);
            Map<String, Object> job = Calls.json(r);
            String status = Util.str(job, "status_url"), result = Util.str(job, "response_url");
            if (!sameSite(q, status) || !sameSite(q, result)) return Answer.no(502, q.company() + " answered with an address that isn't its own: the studio stopped there.");
            long since = System.currentTimeMillis();
            while (true) {
                Net.Res s = Calls.get(status, h, q.timeout());
                if (s.status() != 200 && s.status() != 202) return q.refused(s);
                String st = Util.str(Calls.json(s), Keys.STATUS);
                if (st.equals("COMPLETED")) break;
                if (!st.equals("IN_QUEUE") && !st.equals("IN_PROGRESS")) return Answer.no(502, q.company() + " stopped the job (" + st + ").");
                if (!Calls.waitMore(since, q.timeout())) return Answer.no(504, q.company() + " is still making it: try again later.");
            }
            Net.Res done = Calls.get(result, h, q.timeout());
            if (done.status() != 200) return q.refused(done);
            Object v = Calls.json(done).get("video");
            String url = v instanceof List<?> l && !l.isEmpty() ? Util.str(Util.map(l.get(0)), "url") : Util.str(Util.map(v), "url");
            if (url.isEmpty()) return Answer.no(502, q.company() + " answered without a video.");
            return Calls.fetch(q, url, q.role() == ModelRole.CUTOUT ? "video/webm" : "video/mp4");
        } catch (Net.PubError e) {
            return q.unreachable(e);
        } catch (RuntimeException e) {
            return Answer.no(502, q.company() + " answered in a way the studio can't read.");
        }
    }

    /** The key goes only to fal's own addresses: the status and answer addresses must be on the queue's own host. */
    private static boolean sameSite(Asked q, String url) {
        try { return java.net.URI.create(url).getHost().equals(java.net.URI.create(q.address()).getHost()); } catch (RuntimeException e) { return false; }
    }

    static String res(String asked) {
        return switch (asked.toLowerCase(java.util.Locale.ROOT)) { case "480p" -> "480P"; case "1080p" -> "1080P"; default -> "768P"; };
    }
}
