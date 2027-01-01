package testsupport.runner;

import com.sun.net.httpserver.HttpServer;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;
import testsupport.helpers.Programs;
import testsupport.helpers.TempDirs;
import testsupport.helpers.Text;
import testsupport.helpers.standins.FakeAmbientCg;
import testsupport.helpers.standins.FakeCommons;
import testsupport.helpers.standins.FakeCremaD;
import testsupport.helpers.standins.FakeGemini;
import testsupport.helpers.standins.FakeGoogle;
import testsupport.helpers.standins.FakeInstagram;
import testsupport.helpers.standins.FakeLottie;
import testsupport.helpers.standins.FakeNasa;
import testsupport.helpers.standins.FakeOnline;
import testsupport.helpers.standins.FakeOpenverse;
import testsupport.helpers.standins.Mock;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The studio under test: its temporary folder, the stand-in sites around it, and the server itself. */
final class TestStudio implements AutoCloseable {
    final TestContext ctx;
    private final Path tmp, classes, log;
    private final List<HttpServer> standIns = new ArrayList<>();
    private Process server;
    private boolean finished;

    private TestStudio(Path tmp, Path classes, TestContext ctx) {
        this.tmp = tmp;
        this.classes = classes;
        this.ctx = ctx;
        this.log = tmp.resolve("server.log");
    }

    static TestStudio start(boolean oldData) throws IOException {
        TracerSignal.on();   // first: while the map is built, it adds what every java started from here needs
        if (up())   // something else is on the test port: the tests would talk to it instead of their own server
            fail("Port " + TestEnvironment.PORT + " is already in use (another Pixel Studios?). Stop it, then run the tests again.");
        Path tmp = Files.createTempDirectory("pixelstudios-test-").toRealPath();
        Path data = tmp.resolve("data"), watch = tmp.resolve("watch");
        Files.createDirectories(watch);
        if (oldData) OldLayout.seed(data);
        Files.createDirectories(tmp.resolve("configs"));
        Files.writeString(tmp.resolve("configs").resolve("addresses.json"), addresses());
        Path tall = Media.makeVideo(tmp.resolve("tall.mp4"), 720, 1280, 3, true, 24);
        Path wide = Media.makeVideo(tmp.resolve("wide.mp4"), 1280, 720, 3, false, 25);
        Path classes = TempDirs.make("pixelstudios-test-classes-");
        TestEnvironment.EXTRA.put("PIXEL_STUDIOS_CLASSES", classes.resolve("classes").toString());   // (code review 2026-12-08 #4) never the real build/classes
        TestStudio s = new TestStudio(tmp, classes, new TestContext(data, watch, tall, wide));
        s.startStandIns();
        s.startServer(data);
        return s;
    }

    /** The tests' own addresses.json (PIXEL_STUDIOS_CONFIGS): every outside address pointed at a stand-in. It wins over
     *  the studio's and the add-ons' config files, so no test goes outside. */
    private static String addresses() {
        String ig = "http://127.0.0.1:" + TestEnvironment.IG_PORT, g = "http://127.0.0.1:" + TestEnvironment.G_PORT, cm = "http://127.0.0.1:" + TestEnvironment.CM_PORT;
        Map<String, String> ours = new LinkedHashMap<>();
        ours.put("graphApi", ig);
        ours.put("graphUpload", ig + "/up");
        ours.put("googleAuth", g + "/auth");
        ours.put("googleToken", g + "/token");
        ours.put("googleRevoke", g + "/revoke");
        ours.put("youtubeApi", g + "/yt");
        ours.put("youtubeUpload", g + "/upload");
        ours.put("youtubeThumbnail", g + "/thumb");
        ours.put("openverseApi", "http://127.0.0.1:" + TestEnvironment.OV_PORT + "/v1");
        ours.put("commonsApi", cm + "/w/api.php");
        ours.put("wikidataApi", cm + "/wikidata");
        ours.put("ambientcgApi", "http://127.0.0.1:" + TestEnvironment.AC_PORT + "/api/v2");
        ours.put("ambientcgSite", "http://127.0.0.1:" + TestEnvironment.AC_PORT);
        ours.put("nasaApi", "http://127.0.0.1:" + TestEnvironment.NASA_PORT + "/api");
        ours.put("nasaFiles", "http://127.0.0.1:" + TestEnvironment.NASA_PORT);
        ours.put("cremadApi", "http://127.0.0.1:" + TestEnvironment.CREMAD_PORT);
        ours.put("geminiVoicesApi", "http://127.0.0.1:" + TestEnvironment.GEMINI_PORT + "/v1beta");
        String co = "http://127.0.0.1:" + TestEnvironment.ONLINE_PORT + "/co/";   // (2027-01-01) the online models' companies
        ours.put("geminiApi", co + "google/v1beta");
        ours.put("cloudflareApi", co + "cloudflare");
        ours.put("falQueue", co + "fal");
        ours.put("sarvamApi", co + "sarvam");
        ours.put("elevenLabsApi", co + "elevenlabs");
        ours.put("groqApi", co + "groq/openai/v1");
        ours.put("voyageApi", co + "voyage");
        ours.put("photoroomApi", co + "photoroom");
        ours.put("sightengineApi", co + "sightengine");
        ours.put("vizardApi", co + "vizard");
        ours.put("opusClipApi", co + "opusclip");
        ours.put("shotstackApi", co + "shotstack");
        ours.put("creatomateApi", co + "creatomate");
        ours.put("lottieApi", "http://127.0.0.1:" + TestEnvironment.LT_PORT + "/graphql");
        return JsonValue.of(ours).toString();
    }

    private void startStandIns() {
        Mock.reset();
        Path sound = tmp.resolve("ov.mp3"), aiff = tmp.resolve("ov.aif"), png = tmp.resolve("cm.png");
        Media.ffmpeg("-f", "lavfi", "-i", "sine=frequency=440:duration=2", "-c:a", "libmp3lame", sound);
        Media.ffmpeg("-f", "lavfi", "-i", "sine=frequency=660:duration=2", aiff);
        Media.ffmpeg("-f", "lavfi", "-i", "color=c=red:s=300x400", "-frames:v", "1", png);
        FakeOpenverse.SOUND = Text.bytes(sound);
        FakeOpenverse.AIFF = Text.bytes(aiff);
        FakeCremaD.SOUND = FakeOpenverse.SOUND;
        Path wav = tmp.resolve("gm.wav");
        Media.ffmpeg("-f", "lavfi", "-i", "sine=frequency=330:duration=1.2:sample_rate=24000", "-c:a", "pcm_s16le", wav);
        FakeGemini.WAV = Text.bytes(wav);
        FakeOnline.WAV = FakeGemini.WAV;
        FakeCommons.PNG = Text.bytes(png);
        FakeCommons.VIDEO = Text.bytes(ctx.wide);
        FakeLottie.PNG = FakeCommons.PNG;
        FakeOnline.PNG = FakeCommons.PNG;
        Path jpg = tmp.resolve("ac.jpg");
        Media.ffmpeg("-f", "lavfi", "-i", "color=c=brown:s=64x64", "-frames:v", "1", jpg);
        FakeAmbientCg.JPG = Text.bytes(jpg);
        standIns.add(new FakeInstagram().serve(TestEnvironment.IG_PORT));
        standIns.add(new FakeGoogle().serve(TestEnvironment.G_PORT));
        standIns.add(new FakeOpenverse().serve(TestEnvironment.OV_PORT));
        standIns.add(new FakeCommons().serve(TestEnvironment.CM_PORT));
        standIns.add(new FakeNasa().serve(TestEnvironment.NASA_PORT));
        standIns.add(new FakeLottie().serve(TestEnvironment.LT_PORT));
        standIns.add(new FakeAmbientCg().serve(TestEnvironment.AC_PORT));
        standIns.add(new FakeGemini().serve(TestEnvironment.GEMINI_PORT));
        standIns.add(new FakeCremaD().serve(TestEnvironment.CREMAD_PORT));
        standIns.add(new FakeOnline().serve(TestEnvironment.ONLINE_PORT));
    }

    private void startServer(Path data) {
        Map<String, String> env = new LinkedHashMap<>();
        env.put("PIXEL_STUDIOS_DATA", data.toString());
        env.put("PIXEL_STUDIOS_PORT", String.valueOf(TestEnvironment.PORT));
        env.put("PIXEL_STUDIOS_POLL_MS", "0");   // (test-only) no real waiting between looks at a long online job
        env.put("PIXEL_STUDIOS_AUTOPILOT_REMOTE_PORTS", String.valueOf(TestEnvironment.AP_REMOTE));   // (test-only: that stand-in counts as a paid online provider)
        env.put("PIXEL_STUDIOS_CONFIGS", tmp.resolve("configs").toString());
        env.put("PIXEL_STUDIOS_CHUNK", String.valueOf(TestEnvironment.CHUNK));
        env.put("PIXEL_STUDIOS_FAST_SCHEDULE", "1");
        env.put("PIXEL_STUDIOS_RATE_WAIT", "1");
        env.put("PIXEL_STUDIOS_STALL_MS", "1500");
        env.put("PIXEL_STUDIOS_PREP_STUCK_MS", "5000");
        env.put("PIXEL_STUDIOS_STALLED_FAIL_MS", "7000");
        server = Programs.start(log, env, "./run.sh");
        Runtime.getRuntime().addShutdownHook(new Thread(() -> Programs.kill(server)));
        if (TracerSignal.on()) {   // building the map: start-up ends when the port opens (server.start() is the last step)
            waitFor(() -> Programs.listening(TestEnvironment.PORT), 300);
            TracerSignal.tell("GROUP _ready");
        }
        waitFor(TestStudio::up, 120);
    }

    private void waitFor(java.util.function.BooleanSupplier there, int seconds) {
        long end = System.currentTimeMillis() + seconds * 1000L;
        while (!there.getAsBoolean()) {
            if (!server.isAlive()) fail("The server stopped while starting:\n" + tail(60));
            if (System.currentTimeMillis() > end) {
                Programs.kill(server);
                fail("The server did not start in " + seconds + " s:\n" + tail(60));
            }
            testsupport.helpers.Api.sleep(0.5);
        }
    }

    private static boolean up() {
        try {
            return Http.trySend(TestEnvironment.B + "/api/state", "GET", null, Map.of(), 2).status() == 200;
        } catch (IOException e) {
            return false;
        }
    }

    private String tail(int lines) {
        try {
            List<String> all = new String(Files.readAllBytes(log), java.nio.charset.StandardCharsets.UTF_8).lines().toList();
            return String.join("\n", all.subList(Math.max(0, all.size() - lines), all.size()));
        } catch (IOException e) {
            return "(no log)";
        }
    }

    /** Stop the studio, show its log when something failed, and clear up (unless the folder is to be kept). */
    void finish(boolean keepFiles, boolean showLog) {
        if (finished) return;
        finished = true;
        TracerSignal.tell("GROUP _shutdown");
        Programs.kill(server);
        TracerSignal.tell("END");
        if (showLog) System.out.println("\n--- server log (last 40 lines) ---\n" + tail(40));
        TempDirs.remove(classes);
        TempDirs.removeMine();
        if (keepFiles) System.out.println("(test files kept in " + tmp + ")");
        else TempDirs.remove(tmp);
    }

    @Override public void close() {
        Programs.kill(server);
        standIns.forEach(s -> s.stop(0));
    }

    private static void fail(String why) {
        System.err.println(why);
        System.exit(1);
    }
}
