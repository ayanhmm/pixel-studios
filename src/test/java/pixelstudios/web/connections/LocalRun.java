package pixelstudios.web.connections;

import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;

import java.nio.file.Path;
import java.util.Map;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;

/** What the parts of local_models share: the models it added, and the video whose scenes they make. */
final class LocalRun {
    final TestContext ctx;
    /** The stand-in model's folder, and the entry as it was read from there (what new entries start from). */
    Path folder;
    JsonValue base;
    /** The voice, word timing and renderer entries. */
    JsonValue voice, timing, renderer;
    /** The project on the local renderer, its video "Made here" and that video's two scenes. */
    JsonValue project;
    String rr, c1, c2;
    /** The HTML of a scene. */
    static final String SCENE = "<div class=\"ps-scene\" style=\"position:absolute;inset:0;background:url('/graphics/template-samples/place.svg') center/cover\"><img src=\"/graphics/template-samples/character-a.svg\"></div>";

    LocalRun(TestContext ctx) { this.ctx = ctx; }

    /** A new entry like the one read from the folder, with these changes. */
    JsonValue entry(Object... changes) { return base.with(changes); }

    /** The local model's record in the state. */
    static JsonValue model(String id) { return testsupport.helpers.Api.state().get("local_models").byId(id); }

    String render(String clip) { return "/api/reels/" + rr + "/clips/" + clip + "/render"; }
    String clip(String clip) { return "/api/reels/" + rr + "/clips/" + clip; }

    /** Scene 1 as the state has it now. */
    JsonValue scene1() { return reel(rr).get("clips").byId(c1); }

    static int post(String path, Object body) { return Http.call("POST", path, body).status(); }

    static Http.Res upload(String path, byte[] data, String name) { return Http.raw("POST", path, data, Map.of("X-Filename", name)); }

    static void sine(String source, Path to) { Media.ffmpeg("-f", "lavfi", "-i", source, to); }

    static JsonValue get(String path) { return ok("GET", path, null); }
}
