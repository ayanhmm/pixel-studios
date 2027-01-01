package pixelstudios.addons.onlinemodels;

import pixelstudios.ai.ModelRole;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Vizard's clipping API (2027-01-01), docs.vizard.ai: POST …/open-api/v1/project/create with the VIZARDAI_API_KEY header,
 * {videoUrl, videoType, lang, preferLength} → projectId; GET …/project/query/{id} until code 2000 → videos[] {videoUrl, title,
 * videoMsDuration, viralScore}. The clips' addresses last 7 days, so the card offers Save to Library.
 */
final class VizardAsk {
    private VizardAsk() {}

    static Answer ask(Asked q) throws InterruptedException {
        if (q.role() != ModelRole.CLIPPER) return Answer.no(400, q.name() + " can't do that.");
        Map<String, Object> ask = q.ask();
        String video = Util.str(ask, "video_url");
        if (!video.startsWith("https://")) return Answer.no(400, "Vizard takes a video at a public https address, or a YouTube address.");
        boolean youtube = video.matches("https://(www\\.)?(youtube\\.com|youtu\\.be)/.*");
        Map<String, Object> body = Util.obj("videoUrl", video, "videoType", youtube ? 2 : 1, "lang", Util.str(ask, "language").isEmpty() ? "auto" : Util.str(ask, "language"),
                "preferLength", List.of(0));
        if (!youtube) body.put("ext", video.replaceAll("[?#].*", "").replaceAll(".*\\.", "").toLowerCase(java.util.Locale.ROOT));
        Map<String, String> h = Map.of("VIZARDAI_API_KEY", q.key());
        try {
            Net.Res r = Calls.postJson(q.address() + "/project/create", h, body, q.timeout());
            Map<String, Object> a = Calls.json(r);
            if (r.status() != 200 || Util.num(a, "code") != 2000) return q.refused(r);
            String project = Util.str(a, "projectId").isEmpty() ? String.valueOf((long) Util.num(a, "projectId")) : Util.str(a, "projectId");
            if (!project.matches("[0-9A-Za-z_-]{1,64}")) return Answer.no(502, "Vizard answered without a project.");
            long since = System.currentTimeMillis();
            while (true) {
                Net.Res s = Calls.get(q.address() + "/project/query/" + project, h, q.timeout());
                Map<String, Object> st = Calls.json(s);
                int code = (int) Util.num(st, "code");
                if (s.status() == 200 && code == 2000) {
                    List<Object> clips = new ArrayList<>();
                    for (Map<String, Object> v : Util.maps(st.get("videos")))
                        clips.add(Util.obj("url", Util.str(v, "videoUrl"), "title", Util.str(v, "title"), "seconds", Util.num(v, "videoMsDuration") / 1000.0, "score", Util.str(v, "viralScore")));
                    return Answer.json(Util.obj("clips", clips));
                }
                if (s.status() != 200 || code != 1000) return q.refused(s);
                if (!Calls.waitMore(since, q.timeout())) return Answer.no(504, "Vizard is still cutting clips: try again later.");
            }
        } catch (Net.PubError e) {
            return q.unreachable(e);
        } catch (RuntimeException e) {
            return Answer.no(502, "Vizard answered in a way the studio can't read.");
        }
    }
}
