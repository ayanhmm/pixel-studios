package pixelstudios.web.videos;

import testsupport.helpers.Api;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;
import testsupport.helpers.Text;

import java.nio.file.Path;
import java.util.Map;

/** Small things the video groups share. */
final class VideoHelp {
    private VideoHelp() {}

    /** The status of a POST with a JSON body. */
    static int post(String path, Object body) { return Http.call("POST", path, body).status(); }

    /** Send a file's bytes under a name. */
    static Http.Res send(String path, Path file, String name) { return send(path, Text.bytes(file), name); }

    static Http.Res send(String path, byte[] data, String name) { return Http.raw("POST", path, data, Map.of("X-Filename", name)); }

    static JsonValue site(String id) { return Api.state().get("sites").byId(id); }

    static JsonValue clip(String rid, int i) { return Api.reel(rid).get("clips").get(i); }

    /** A copy of a file, newly made (the watcher takes only what arrived after it was asked to wait). */
    static Path drop(Path to, Path from) { return Text.write(to, Text.bytes(from)); }

    /** One still picture drawn by ffmpeg. */
    static Path picture(Path to, String source) {
        Media.ffmpeg("-f", "lavfi", "-i", source, "-frames:v", "1", to);
        return to;
    }
}
