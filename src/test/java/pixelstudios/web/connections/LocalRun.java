package pixelstudios.web.connections;

import testsupport.helpers.Ctx;
import testsupport.helpers.Http;
import testsupport.helpers.J;
import testsupport.helpers.Media;

import java.nio.file.Path;
import java.util.Map;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;

/** What the parts of local_models share: the models it added, and the video whose scenes they make. */
final class LocalRun {
    final Ctx ctx;
    /** The stand-in model's folder, and the entry as it was read from there (what new entries start from). */
    Path folder;
    J base;
    /** The voice, word timing and renderer entries. */
    J voice, timing, renderer;
    /** The project on the local renderer, its video "Made here" and that video's two scenes. */
    J project;
    String rr, c1, c2;
    /** The HTML of a scene. */
    static final String SCENE = "<div class=\"ps-scene\" style=\"position:absolute;inset:0;background:url('/template-samples/place.svg') center/cover\"><img src=\"/template-samples/character-a.svg\"></div>";

    LocalRun(Ctx ctx) { this.ctx = ctx; }

    /** A new entry like the one read from the folder, with these changes. */
    J entry(Object... changes) { return base.with(changes); }

    /** The local model's record in the state. */
    static J model(String id) { return testsupport.helpers.Api.state().get("local_models").byId(id); }

    String render(String clip) { return "/api/reels/" + rr + "/clips/" + clip + "/render"; }
    String clip(String clip) { return "/api/reels/" + rr + "/clips/" + clip; }

    /** Scene 1 as the state has it now. */
    J scene1() { return reel(rr).get("clips").byId(c1); }

    static int post(String path, Object body) { return Http.call("POST", path, body).status(); }

    static Http.Res upload(String path, byte[] data, String name) { return Http.raw("POST", path, data, Map.of("X-Filename", name)); }

    static void sine(String source, Path to) { Media.ffmpeg("-f", "lavfi", "-i", source, to); }

    static J get(String path) { return ok("GET", path, null); }
}
