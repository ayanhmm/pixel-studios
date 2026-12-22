package pixelstudios.web.catalog;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;
import testsupport.helpers.Programs;
import testsupport.helpers.Text;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: pictures (a project's picture). */
final class PicturesTests {
    private PicturesTests() {}

    static Path makeImage(Path path, int w, int h) {
        Media.ffmpeg("-f", "lavfi", "-i", "testsrc2=size=" + w + "x" + h, "-frames:v", "1", path);
        return path;
    }

    /** The answer starts with these bytes. */
    static boolean startsWith(Http.Res r, int... bytes) {
        byte[] want = new byte[bytes.length];
        for (int i = 0; i < bytes.length; i++) want[i] = (byte) bytes[i];
        return r.bytes().length >= want.length && Arrays.equals(Arrays.copyOf(r.bytes(), want.length), want);
    }

    static void pictures(TestContext ctx) {
        Path tmp = ctx.tmp();
        Path big = makeImage(tmp.resolve("photo.jpg"), 1200, 900);
        Path logo = makeImage(tmp.resolve("logo.png"), 600, 600);
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "Pic Test", "site", "kling"));
        String pid = p.str("id"), picture = "/api/projects/" + pid + "/picture";
        Http.Res r = Calls.upload(picture, Text.bytes(big), "photo.jpg");
        // (2026-12-21) a new project's id is proj- and 16 hex digits, and its picture file starts with that id (it took the name before)
        check(r.status() == 200 && r.json().str("picture").startsWith("media/images/projects/" + pid + "-") && r.json().str("picture").endsWith(".jpg"), r);
        JsonValue d = r.json();
        Path first = ctx.data.resolve(d.str("picture"));
        check(Files.exists(first) && Media.imageSize(first).stream().mapToInt(x -> x).max().getAsInt() == 320, Media.imageSize(first));
        eq(Calls.projectOf(pid).get("picture"), d.str("picture"));
        Http.Res body = Http.call("GET", "/user-data/" + d.str("picture"));
        check(body.status() == 200 && startsWith(body, 0xff, 0xd8, 0xff), "a JPEG should be served");
        // replacing keeps PNGs as PNG and removes the old file
        Http.Res r2 = Calls.upload(picture, Text.bytes(logo), "logo.png");
        check(r2.status() == 200 && r2.json().str("picture").endsWith(".png") && !Files.exists(first) && Files.exists(ctx.data.resolve(r2.json().str("picture"))));
        JsonValue d2 = r2.json();
        // not a picture
        Http.Res r3 = Calls.upload(picture, "hello".getBytes(StandardCharsets.UTF_8), "notes.txt");
        check(r3.status() == 400);
        r3 = Calls.upload(picture, "not really".getBytes(StandardCharsets.UTF_8), "fake.jpg");
        check(r3.status() == 400 && r3.error().contains("picture"));
        check(Calls.upload("/api/projects/nope/picture", Text.bytes(logo), "logo.png").status() == 404);
        // only pictures inside images/ are served
        for (String path : List.of("/user-data/media/images/../../settings/settings.json", "/user-data/work/projects/" + pid + ".json")) {
            String out = Programs.run("curl", "-s", "-o", "/dev/null", "-w", "%{http_code}", "--path-as-is", TestEnvironment.B + path).stdout();
            check(out.equals("403") || out.equals("404"), path, out);
        }
        // remove; and deleting a project removes its picture
        JsonValue d4 = Api.delete(picture);
        check(!d4.has("picture") && !Files.exists(ctx.data.resolve(d2.str("picture"))));
        JsonValue d6 = Calls.upload(picture, Text.bytes(logo), "logo.png").json();
        Path pic = ctx.data.resolve(d6.str("picture"));
        Api.delete("/api/projects/" + pid);
        check(!Files.exists(pic));
    }
}
