package pixelstudios.web.connections;

import static testsupport.helpers.Check.check;
import java.util.Map;
import java.util.List;
import java.util.ArrayList;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.io.IOException;
import testsupport.helpers.Text;
import testsupport.helpers.Steps;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Http;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.TestContext;
import testsupport.helpers.Api;

/** Requests waiting on a model don't hold up everything else. Test group: model_queue_threads. */
final class ModelQueueTests {
    private ModelQueueTests() {}

    /** A POST with a JSON body that gives up after these seconds. */
    private static Http.Res within(String path, JsonValue body, int seconds) throws IOException {
        return Http.trySend(TestEnvironment.B + path, "POST", body.toString().getBytes(StandardCharsets.UTF_8), Map.of("Content-Type", "application/json"), seconds);
    }
    /**
     * Code review 2026-12-08 #44: many requests waiting their turn on a model (here 18 scorings behind a slow one) don't
     * take every request thread: a small change still answers at once.
     */
    static void modelQueueThreads(TestContext ctx) {
        Steps.Model stand = Steps.standIn(ctx, "rv44-score", "score");
        JsonValue m = stand.m();
        Path pic = Steps.png(ctx.tmp().resolve("rv44.png"), "green", "200x200");
        JsonValue im = Steps.under(Steps.upload("/api/images/upload?name=TEST%20rv44", pic, "rv44.png"), "image");
        Path slow = Text.write(stand.folder().resolve("slow"), "x");
        List<Steps.Background<Http.Res>> waiting = new ArrayList<>();
        Http.Res answered = null;
        String none = null;
        double took;
        try {
            for (int i = 0; i < 18; i++)
                waiting.add(new Steps.Background<>(() -> Http.send(TestEnvironment.B + "/api/images/" + im.str("id") + "/score", "POST",
                        JsonValue.obj("via", m.str("id")).toString().getBytes(StandardCharsets.UTF_8), Map.of("Content-Type", "application/json"), 120)));
            Api.sleep(1.5);
            long t0 = System.currentTimeMillis();
            try {
                answered = within("/api/library", JsonValue.obj("kind", "hashtags", "name", "TEST rv44", "text", "#rv44"), 3);
            } catch (IOException e) {   // (no answer within 3 s)
                none = "no answer: " + e;
            }
            took = (System.currentTimeMillis() - t0) / 1000.0;
        } finally {
            Steps.unlink(slow);
        }
        for (var w : waiting) w.join(120);
        check(answered != null && answered.status() == 200 && took < 2.5, answered, none, took);
        Api.delete("/api/library/" + answered.json().str("id"));
        Api.delete("/api/images/" + im.str("id"));
        Api.delete("/api/local-models/" + m.str("id"));
    }
}
