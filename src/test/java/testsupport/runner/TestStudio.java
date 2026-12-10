package testsupport.runner;

import com.sun.net.httpserver.HttpServer;
import testsupport.helpers.Ctx;
import testsupport.helpers.Env;
import testsupport.helpers.Http;
import testsupport.helpers.Media;
import testsupport.helpers.Proc;
import testsupport.helpers.TempDirs;
import testsupport.helpers.Text;
import testsupport.helpers.standins.FakeCommons;
import testsupport.helpers.standins.FakeGoogle;
import testsupport.helpers.standins.FakeInstagram;
import testsupport.helpers.standins.FakeLottie;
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
    final Ctx ctx;
    private final Path tmp, classes, log;
    private final List<HttpServer> standIns = new ArrayList<>();
    private Process server;
    private boolean finished;

    private TestStudio(Path tmp, Path classes, Ctx ctx) {
        this.tmp = tmp;
        this.classes = classes;
        this.ctx = ctx;
        this.log = tmp.resolve("server.log");
    }

    static TestStudio start(boolean oldData) throws IOException {
        TracerSignal.on();   // first: while the map is built, it adds what every java started from here needs
        if (up())   // something else is on the test port: the tests would talk to it instead of their own server
            fail("Port " + Env.PORT + " is already in use (another Pixel Studios?). Stop it, then run the tests again.");
        Path tmp = Files.createTempDirectory("pixelstudios-test-").toRealPath();
        Path data = tmp.resolve("data"), watch = tmp.resolve("watch");
        Files.createDirectories(watch);
        if (oldData) OldLayout.seed(data);
        Files.writeString(tmp.resolve("settings.txt"), settings());
        Path tall = Media.makeVideo(tmp.resolve("tall.mp4"), 720, 1280, 3, true, 24);
        Path wide = Media.makeVideo(tmp.resolve("wide.mp4"), 1280, 720, 3, false, 25);
        Path classes = TempDirs.make("pixelstudios-test-classes-");
        Env.EXTRA.put("PIXEL_STUDIOS_CLASSES", classes.resolve("classes").toString());   // (code review 2026-12-08 #4) never the real build/classes
        TestStudio s = new TestStudio(tmp, classes, new Ctx(data, watch, tall, wide));
        s.startStandIns();
        s.startServer(data);
        return s;
    }

    /** settings.txt with every outside address pointed at a stand-in. */
    private static String settings() {
        String ig = "http://127.0.0.1:" + Env.IG_PORT, g = "http://127.0.0.1:" + Env.G_PORT, cm = "http://127.0.0.1:" + Env.CM_PORT;
        Map<String, String> ours = new LinkedHashMap<>();
        ours.put("graphApi", ig);
        ours.put("graphUpload", ig + "/up");
        ours.put("googleAuth", g + "/auth");
        ours.put("googleToken", g + "/token");
        ours.put("googleRevoke", g + "/revoke");
        ours.put("youtubeApi", g + "/yt");
        ours.put("youtubeUpload", g + "/upload");
        ours.put("youtubeThumbnail", g + "/thumb");
        ours.put("openverseApi", "http://127.0.0.1:" + Env.OV_PORT + "/v1");
        ours.put("commonsApi", cm + "/w/api.php");
        ours.put("wikidataApi", cm + "/wikidata");
        ours.put("lottieApi", "http://127.0.0.1:" + Env.LT_PORT + "/graphql");
        List<String> lines = new ArrayList<>(Text.read(Env.ROOT.resolve("settings.txt")).lines().toList());
        ours.forEach((k, v) -> {
            boolean found = false;
            for (int i = 0; i < lines.size(); i++)
                if (lines.get(i).split("=", 2)[0].strip().equals(k)) {
                    lines.set(i, k + " = " + v);
                    found = true;
                }
            if (!found) lines.add(k + " = " + v);   // an add-on's own address (the open APIs'): a line here wins over its folder's, so no test goes outside
        });
        return String.join("\n", lines);
    }

    private void startStandIns() {
        Mock.reset();
        Path sound = tmp.resolve("ov.mp3"), aiff = tmp.resolve("ov.aif"), png = tmp.resolve("cm.png");
        Media.ffmpeg("-f", "lavfi", "-i", "sine=frequency=440:duration=2", "-c:a", "libmp3lame", sound);
        Media.ffmpeg("-f", "lavfi", "-i", "sine=frequency=660:duration=2", aiff);
        Media.ffmpeg("-f", "lavfi", "-i", "color=c=red:s=300x400", "-frames:v", "1", png);
        FakeOpenverse.SOUND = Text.bytes(sound);
        FakeOpenverse.AIFF = Text.bytes(aiff);
        FakeCommons.PNG = Text.bytes(png);
        FakeCommons.VIDEO = Text.bytes(ctx.wide);
        FakeLottie.PNG = FakeCommons.PNG;
        standIns.add(new FakeInstagram().serve(Env.IG_PORT));
        standIns.add(new FakeGoogle().serve(Env.G_PORT));
        standIns.add(new FakeOpenverse().serve(Env.OV_PORT));
        standIns.add(new FakeCommons().serve(Env.CM_PORT));
        standIns.add(new FakeLottie().serve(Env.LT_PORT));
    }

    private void startServer(Path data) {
        Map<String, String> env = new LinkedHashMap<>();
        env.put("PIXEL_STUDIOS_DATA", data.toString());
        env.put("PIXEL_STUDIOS_PORT", String.valueOf(Env.PORT));
        env.put("PIXEL_STUDIOS_AUTOPILOT_REMOTE_PORTS", String.valueOf(Env.AP_REMOTE));   // (test-only: that stand-in counts as a paid online provider)
        env.put("PIXEL_STUDIOS_SETTINGS", tmp.resolve("settings.txt").toString());
        env.put("PIXEL_STUDIOS_CHUNK", String.valueOf(Env.CHUNK));
        env.put("PIXEL_STUDIOS_FAST_SCHEDULE", "1");
        env.put("PIXEL_STUDIOS_RATE_WAIT", "1");
        env.put("PIXEL_STUDIOS_STALL_MS", "1500");
        env.put("PIXEL_STUDIOS_PREP_STUCK_MS", "5000");
        env.put("PIXEL_STUDIOS_STALLED_FAIL_MS", "7000");
        server = Proc.start(log, env, "./run.sh");
        Runtime.getRuntime().addShutdownHook(new Thread(() -> Proc.kill(server)));
        if (TracerSignal.on()) {   // building the map: start-up ends when the port opens (server.start() is the last step)
            waitFor(() -> Proc.listening(Env.PORT), 300);
            TracerSignal.tell("GROUP _ready");
        }
        waitFor(TestStudio::up, 120);
    }

    private void waitFor(java.util.function.BooleanSupplier there, int seconds) {
        long end = System.currentTimeMillis() + seconds * 1000L;
        while (!there.getAsBoolean()) {
            if (!server.isAlive()) fail("The server stopped while starting:\n" + tail(60));
            if (System.currentTimeMillis() > end) {
                Proc.kill(server);
                fail("The server did not start in " + seconds + " s:\n" + tail(60));
            }
            testsupport.helpers.Api.sleep(0.5);
        }
    }

    private static boolean up() {
        try {
            return Http.trySend(Env.B + "/api/state", "GET", null, Map.of(), 2).status() == 200;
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
        Proc.kill(server);
        TracerSignal.tell("END");
        if (showLog) System.out.println("\n--- server log (last 40 lines) ---\n" + tail(40));
        TempDirs.remove(classes);
        TempDirs.removeMine();
        if (keepFiles) System.out.println("(test files kept in " + tmp + ")");
        else TempDirs.remove(tmp);
    }

    @Override public void close() {
        Proc.kill(server);
        standIns.forEach(s -> s.stop(0));
    }

    private static void fail(String why) {
        System.err.println(why);
        System.exit(1);
    }
}
