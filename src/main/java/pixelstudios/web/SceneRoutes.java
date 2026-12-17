package pixelstudios.web;

import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.videos.api.SceneRenderService;
import java.util.List;

/** Making a scene and its voice: {@code POST /reels/<rid>/clips/<cid>/…}. Outside the lock. */
public final class SceneRoutes {
    private static SceneRenderService service;

    /** app.Main calls this before anything runs. */
    public static void use(SceneRenderService service) {
        SceneRoutes.service = service;
    }

    static Response route(Request q) {
        List<String> p = q.parts();
        if (p.size() < 5 || !p.get(0).equals("reels") || !p.get(2).equals("clips") || !q.method().equals("POST")) return null;
        String reel = p.get(1), clip = p.get(3);
        if (p.size() == 5 && p.get(4).equals("render")) return service.render(reel, clip, q.body());
        if (p.size() == 5 && p.get(4).equals("voice")) return service.makeVoice(reel, clip, q.body());
        if (p.size() == 6 && p.get(4).equals("voice") && p.get(5).equals("upload")) return service.uploadVoice(reel, clip, q);
        if (p.size() == 5 && p.get(4).equals("voice-more")) return service.setVoiceMore(reel, clip, q.body());
        if (p.size() == 6 && p.get(4).equals("voice-more") && p.get(5).equals("speak")) return service.speakVoiceMore(reel, clip, q.body());
        if (p.size() == 6 && p.get(4).equals("voice") && p.get(5).equals("use-heard")) return service.useHeardWords(reel, clip, q.body());
        if (p.size() == 6 && p.get(4).equals("voice") && p.get(5).equals("retime")) return service.retimeVoice(reel, clip);
        return null;
    }
}
