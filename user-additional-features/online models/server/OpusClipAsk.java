package pixelstudios.addons.onlinemodels;

import pixelstudios.ai.ModelRole;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * OpusClip's API (2027-01-01), help.opus.pro/api-reference: POST /api/clip-projects {videoUrl}, Bearer token → its id; then
 * GET /api/exportable-clips?q=findByProjectId&projectId=… → clips {title, uriForExport, durationMs}. The API needs a paid plan.
 */
final class OpusClipAsk {
    private OpusClipAsk() {}

    static Answer ask(Asked q) throws InterruptedException {
        if (q.role() != ModelRole.CLIPPER) return Answer.no(400, q.name() + " can't do that.");
        String video = Util.str(q.ask(), "video_url");
        if (!video.startsWith("https://")) return Answer.no(400, "OpusClip takes a video at a public https address, or a YouTube address.");
        Map<String, String> h = Map.of("Authorization", "Bearer " + q.key());
        try {
            Net.Res r = Calls.postJson(q.address() + "/api/clip-projects", h, Util.obj("videoUrl", video), q.timeout());
            if (r.status() != 200 && r.status() != 201) return q.refused(r);
            String project = Util.str(Calls.json(r), "id");
            if (!project.matches("[0-9A-Za-z_-]{1,64}")) return Answer.no(502, "OpusClip answered without a project.");
            long since = System.currentTimeMillis();
            while (true) {
                Net.Res s = Calls.get(q.address() + "/api/exportable-clips?q=findByProjectId&projectId=" + project, h, q.timeout());
                if (s.status() != 200) return q.refused(s);
                List<Object> clips = new ArrayList<>();
                Object data = Calls.json(s).get("data");
                for (Map<String, Object> c : Util.maps(data))
                    if (!Util.str(c, "uriForExport").isEmpty())
                        clips.add(Util.obj("url", Util.str(c, "uriForExport"), "title", Util.str(c, "title"), "seconds", Util.num(c, "durationMs") / 1000.0));
                if (!clips.isEmpty()) return Answer.json(Util.obj("clips", clips));
                if (!Calls.waitMore(since, q.timeout())) return Answer.no(504, "OpusClip is still cutting clips: try again later.");
            }
        } catch (Net.PubError e) {
            return q.unreachable(e);
        } catch (RuntimeException e) {
            return Answer.no(502, "OpusClip answered in a way the studio can't read.");
        }
    }
}
