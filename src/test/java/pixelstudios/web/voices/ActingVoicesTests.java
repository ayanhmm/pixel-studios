package pixelstudios.web.voices;

import testsupport.helpers.Api;
import testsupport.helpers.Fixtures;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Programs;
import testsupport.helpers.Steps;
import testsupport.helpers.TestContext;
import testsupport.helpers.Text;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Test group acting_voices (2026-12-29, the owner's expressive voices spec): voice models that act. A stand-in voice
 * host writes down what the studio sends it. A model that declares nothing gets exactly the old request; one that acts
 * an emotion or takes directions gets them and no studio emotion sound; an emotion it doesn't act keeps the studio's
 * sound; pauses, the owner's own speeds and the card's description and seed go with it; old projects aren't marked.
 */
final class ActingVoicesTests {
    private ActingVoicesTests() {}

    private record Host(JsonValue m, Path folder) {
        List<JsonValue> requests() {
            Path f = folder.resolve("requests.jsonl");
            List<JsonValue> out = new ArrayList<>();
            if (Files.isRegularFile(f)) for (String line : Text.read(f).split("\n")) if (!line.isBlank()) out.add(JsonValue.parse(line));
            return out;
        }
        void forget() { if (Files.exists(folder.resolve("requests.jsonl"))) Steps.unlink(folder.resolve("requests.jsonl")); }
    }

    /** The recording host in models/(folder), with this pixel-host.json beside it (its "acting" is read from there). */
    private static Host host(TestContext ctx, String folder, JsonValue pixelHost) {
        Path dir = ctx.data.resolve("models").resolve(folder);
        Text.write(dir.resolve("serve.py"), Fixtures.recordingVoiceHost());
        Text.write(dir.resolve("pixel-host.json"), pixelHost.toString());
        String python = Programs.must("python3", "-c", "import sys; print(sys.executable)").stdout().strip();
        JsonValue m = ok("/api/local-models", JsonValue.obj("name", "TEST " + folder, "role", "voice", "type", "service", "start", python + " serve.py --port {port}",
                "port", Programs.freePort(), "health", "/health", "idle_minutes", 10, "start_timeout", 30, "folder", folder,
                "languages", JsonValue.arr("en"), "voices", JsonValue.arr("v1")));
        return new Host(m, dir);
    }

    private static JsonValue line(String text, Object... more) {
        JsonValue l = JsonValue.obj("text", text);
        for (int i = 0; i < more.length; i += 2) l.put((String) more[i], more[i + 1]);
        return l;
    }

    /** (2027-01-02) What a delivery with no description sends: its name, in plain words. */
    private static String plain(String emotion) { return "Say it " + emotion + "."; }

    /** A delivery's description, as the Catalog has it. */
    private static String words(String delivery) { return Api.state().get("voice_emotions").get(delivery).str("description"); }

    static void actingVoices(TestContext ctx) {
        Host plain = host(ctx, "av-plain", JsonValue.obj("name", "plain"));
        Host act = host(ctx, "av-act", JsonValue.obj("name", "act", "acting", JsonValue.obj("emotions", JsonValue.arr("sad"),
                "directions", true, "voice_description", true, "seed", true, "takes_speed", false)));
        Host tags = host(ctx, "av-tags", JsonValue.obj("name", "tags", "acting", JsonValue.obj("emotions", JsonValue.arr("sad", "fear"),
                "emotions_by_language", JsonValue.obj("hi", JsonValue.arr("calm")), "seed", true, "takes_speed", false)));
        Host copy = host(ctx, "av-copy", JsonValue.obj("name", "copy", "acting", JsonValue.obj("voice_sample", true)));
        Host borrow = host(ctx, "av-borrow", JsonValue.obj("name", "borrow", "acting", JsonValue.obj("voice_sample", true, "emotion_sample", true, "seed", true, "takes_speed", false)));
        List<JsonValue> made = new ArrayList<>();
        try {
            oldRequest(plain, made);
            acted(act, made);
            unacted(tags, made);
            described(act, made);
            copied(ctx, copy, act, made);
            borrowed(ctx, borrow, act, made);
        } finally {
            for (JsonValue r : made) Steps.drop(r, Api.state().get("projects").byId(r.str("project")));
            for (Host h : List.of(plain, act, tags, copy, borrow)) { ok("/api/local-models/" + h.m().str("id") + "/stop"); Api.delete("/api/local-models/" + h.m().str("id")); }
        }
    }

    /** A video of a new project with this model and this voice card, and the first scene's path. */
    private static String[] video(Host h, JsonValue card, List<JsonValue> made) {
        JsonValue p = Steps.project("TEST " + h.folder().getFileName(), "voice_model", h.m().str("id"));
        if (card != null) ok("/api/projects", JsonValue.obj("id", p.str("id"), "voices", JsonValue.arr(card.with("default", true))));
        JsonValue r = Api.newReel(p.str("id"), "TEST " + h.folder().getFileName() + " v", List.of("a"));
        made.add(r);
        return new String[] {p.str("id"), r.str("id"), "/api/reels/" + r.str("id") + "/clips/" + r.get("clips").get(0).str("id")};
    }

    /** A model that declares nothing: the four old fields and nothing else; the studio's sad speed goes to the model as before. */
    private static void oldRequest(Host h, List<JsonValue> made) {
        String[] v = video(h, JsonValue.obj("name", "A", "voice", "v1"), made);
        ok(v[2], JsonValue.obj("lines", JsonValue.arr(line("Hi there", "emotion", "sad", "direction", "Whisper it."))));
        JsonValue vo = ok(v[2] + "/voice", JsonValue.obj()).get("voice");
        List<JsonValue> reqs = h.requests();
        eq(reqs.size(), 1, reqs);
        JsonValue q = reqs.get(0);
        check(q.keys().equals(Set.of("language", "speed", "text", "voice")), q);
        check(q.is("text", "Hi there") && q.is("voice", "v1") && q.dbl("speed") < 0.9, q);   // sad is slower, sent as before
        check(0.95 < vo.dbl("duration") && vo.dbl("duration") < 1.15, vo);   // the model's own pace (and sad's reverb tail): the studio adds no tempo
        JsonValue card = Steps.projectNow(v[0]).get("voices").get(0);
        check(!card.has("seed") && !card.has("description") && !card.has("sample"), card);   // an old-style card stays as it was
        ok("/api/projects", JsonValue.obj("id", v[0], "voices", JsonValue.arr(card.with("name", "A2"))));
        check(!reel(v[1]).get("clips").get(0).truthy("voice_remake"));
    }

    /** A model that acts: emotion, direction, description and seed; no studio emotion sound; own speeds and pauses kept. */
    private static void acted(Host h, List<JsonValue> made) {
        String[] v = video(h, JsonValue.obj("name", "Gran", "voice", "v1", "description", "An old woman, slow and kind."), made);
        JsonValue card = Steps.projectNow(v[0]).get("voices").get(0);
        check(card.get("seed").dbl() >= 0, card);   // a card with a description gets a seed, kept from then on
        ok(v[2], JsonValue.obj("lines", JsonValue.arr(line("One", "emotion", "sad", "pause_after", 0.5),
                line("Two", "emotion", "angry", "direction", "Shout it from far away."), line("Three", "speed", 1.25))));
        JsonValue vo = ok(v[2] + "/voice", JsonValue.obj()).get("voice");
        List<JsonValue> q = h.requests();
        eq(q.size(), 3, q);
        check(q.get(0).is("emotion", "sad") && q.get(0).is("direction", words("sad")) && q.get(0).dbl("speed") == 1, q.get(0));
        check(!q.get(1).has("emotion") && q.get(1).is("direction", "Shout it from far away.") && q.get(1).dbl("speed") == 1, q.get(1));
        check(!q.get(2).has("emotion") && !q.get(2).has("direction") && q.get(2).dbl("speed") == 1.25, q.get(2));
        check(q.stream().allMatch(x -> x.is("voice_description", "An old woman, slow and kind.") && x.get("seed").dbl() == card.get("seed").dbl()), q);
        // 1 s + 0.5 s pause + 1 s (no angry speed-up) + the third at the owner's 1.25 (0.8 s), with the plain pauses between
        double d = vo.dbl("duration");
        check(2.9 < d && d < 3.6, vo);
        // a direction too long, a description too long, a bad seed
        eq(Steps.post(v[2], JsonValue.obj("lines", JsonValue.arr(line("x", "direction", "y".repeat(301))))), 400);
        eq(Steps.post(v[2], JsonValue.obj("direction", "y".repeat(301))), 400);
        eq(Steps.post("/api/projects", JsonValue.obj("id", v[0], "voices", JsonValue.arr(card.with("description", "d".repeat(301))))), 400);
        eq(Steps.post("/api/projects", JsonValue.obj("id", v[0], "voices", JsonValue.arr(card.with("seed", -1)))), 400);
        // the host's own words reach the owner
        h.forget();
        ok(v[2], JsonValue.obj("lines", JsonValue.arr(line("REFUSE this"))));
        Http.Res bad = Http.call("POST", v[2] + "/voice", JsonValue.obj());
        check(bad.status() == 502 && bad.json().toString().contains("Stand-in refuses"), bad);
        // a changed description marks the scene voice to be made again; the seed stays
        ok(v[2], JsonValue.obj("lines", JsonValue.arr(line("Four"))));
        ok(v[2] + "/voice", JsonValue.obj());
        check(!reel(v[1]).get("clips").get(0).truthy("voice_remake"));
        ok("/api/projects", JsonValue.obj("id", v[0], "voices", JsonValue.arr(card.with("description", "A young man, quick and bright."))));
        check(reel(v[1]).get("clips").get(0).truthy("voice_remake"));
        check(Steps.projectNow(v[0]).get("voices").get(0).get("seed").dbl() == card.get("seed").dbl());
        // a voice piece spoken here gets its direction
        h.forget();
        String rid = v[1], cid = reel(rid).get("clips").get(0).str("id");
        ok("/api/reels/" + rid + "/clips/" + cid + "/voice-more/speak", JsonValue.obj("text", "Over here", "direction", "Call it out."));
        check(h.requests().get(0).is("direction", "Call it out."), h.requests());
    }

    /** (2026-12-30) The direction is the delivery's description as it applies to the scene; a low intensity is said in words;
     *  a delivery with no description falls back to plain words; ▶ in the Catalog sends the same. */
    private static void described(Host h, List<JsonValue> made) {
        String[] v = video(h, null, made);
        h.forget();
        ok(v[2], JsonValue.obj("emotions", JsonValue.obj("angry", JsonValue.obj("description", "Cold anger, very quiet.")), "lines", JsonValue.arr(line("One", "emotion", "angry"),
                line("Two", "emotion", "angry", "intensity", 0.3), line("Three", "emotion", "angry", "direction", "Laugh it off."))));
        ok(v[2] + "/voice", JsonValue.obj());
        List<JsonValue> q = h.requests();
        eq(q.stream().map(x -> x.str("direction")).toList(), List.of("Cold anger, very quiet.", "Cold anger, very quiet. Only a slight touch of it.", "Laugh it off."));
        h.forget();
        ok(v[2], JsonValue.obj("emotions", JsonValue.obj("angry", JsonValue.obj("description", "")), "lines", JsonValue.arr(line("One", "emotion", "angry"))));
        ok(v[2] + "/voice", JsonValue.obj());
        check(h.requests().get(0).is("direction", plain("angry")), h.requests());
        // (2027-01-02) neutral and no delivery send nothing; an old scene's "fear" is read as frightened; "confused" is built in
        h.forget();
        ok(v[2], JsonValue.obj("emotions", JsonValue.obj(), "lines", JsonValue.arr(line("One", "emotion", "neutral"), line("Two"), line("Three", "emotion", "fear"), line("Four", "emotion", "confused"))));
        ok(v[2] + "/voice", JsonValue.obj());
        q = h.requests();
        check(q.size() == 4 && !q.get(0).has("direction") && !q.get(1).has("direction"), q);
        check(q.get(2).is("direction", words("frightened")) && q.get(3).is("direction", words("confused")) && !words("confused").isBlank(), q);
        JsonValue said = Api.get("/api/reels/" + v[1] + "/warnings").get("warnings");
        check(!said.any(w -> w.str("kind").equals("Dialogue delivery")), said);
        h.forget();
        ok("/api/deliveries/sample", JsonValue.obj("name", "sad", "values", JsonValue.obj("description", "Tired and low."), "project", v[0]));
        check(h.requests().get(0).is("direction", "Tired and low.") && h.requests().get(0).dbl("speed") == 1, h.requests());
    }

    /** (2026-12-31) A model that copies a voice hears a voice sample's recording: a line's variant, when it has one. The other kind reads its description. */
    private static void copied(TestContext ctx, Host h, Host words, List<JsonValue> made) {
        String a = Steps.upload("/api/audio/upload?kind=voice&name=TEST%20copy", Steps.sine(ctx.tmp().resolve("copy.mp3"), "sine=f=330:duration=6"), "copy.mp3").str("id");
        ok("/api/voice-samples", JsonValue.obj("name", "TEST copied", "description", "An old man.", "audio", a, "sample_ok", true,
                "variants", JsonValue.arr(JsonValue.obj("delivery", "whisper", "audio", a, "from", 0, "to", 2))));
        String id = Api.state().get("voice_samples").list().stream().filter(x -> x.is("name", "TEST copied")).findFirst().orElseThrow().str("id");
        String[] v = video(h, JsonValue.obj("name", "Old", "sample", id), made), w = video(words, JsonValue.obj("name", "Old", "sample", id), made);
        words.forget();
        JsonValue lines = JsonValue.obj("lines", JsonValue.arr(line("One"), line("Two", "emotion", "whisper")));
        for (String[] x : List.of(v, w)) { ok(x[2], lines); ok(x[2] + "/voice", JsonValue.obj()); }
        List<JsonValue> q = h.requests();
        check(q.size() == 2 && q.get(0).dbl("voice_sample") > 2.5 * q.get(1).dbl("voice_sample") && q.get(1).dbl("voice_sample") > 0, q);
        check(words.requests().stream().allMatch(x -> x.is("voice_description", "An old man.") && !x.has("voice_sample")), words.requests());
    }

    /** (2027-01-01) A model that borrows a feeling: a line's own recording goes with it; a line said in some way is acted first by the
     *  model that takes directions; a plain line has none; the studio puts no sound of the emotion on top. */
    private static void borrowed(TestContext ctx, Host h, Host actor, List<JsonValue> made) {
        String who = Steps.upload("/api/audio/upload?kind=voice&name=TEST%20who", Steps.sine(ctx.tmp().resolve("who.mp3"), "sine=f=330:duration=6"), "who.mp3").str("id");
        String feel = Steps.upload("/api/audio/upload?kind=voice&name=TEST%20feel", Steps.sine(ctx.tmp().resolve("feel.mp3"), "sine=f=440:duration=3"), "feel.mp3").str("id");
        String[] v = video(h, JsonValue.obj("name", "Her", "voice", "v1", "sample", who, "sample_ok", true, "description", "A woman of thirty."), made);
        actor.forget();
        ok(v[2], JsonValue.obj("lines", JsonValue.arr(line("One", "emotion", "angry", "emotion_sample", feel, "intensity", 0.5, "pause_after", 0),
                line("Two", "emotion", "angry", "pause_after", 0), line("Three", "direction", "Close to tears.", "pause_after", 0), line("Four", "pause_after", 0))));
        JsonValue vo = ok(v[2] + "/voice", JsonValue.obj()).get("voice");
        List<JsonValue> q = h.requests(), a = actor.requests();
        eq(a.stream().map(x -> x.str("text") + "|" + x.str("direction") + "|" + x.str("voice_description")).toList(),
                List.of("Two|" + words("angry") + "|A woman of thirty.", "Three|Close to tears.|A woman of thirty."));
        check(q.size() == 4 && q.stream().allMatch(x -> x.dbl("voice_sample") > 2 * 64000 && x.dbl("speed") == 1 && !x.has("direction")), q);
        check(q.get(0).dbl("emotion_sample") > 1.8 * q.get(1).dbl("emotion_sample") && q.get(0).dbl("intensity") == 0.5, q);   // 3 s chosen; 1 s acted
        check(q.get(1).dbl("intensity") == 1 && q.get(2).dbl("emotion_sample") > 60000 && !q.get(3).has("emotion_sample") && !q.get(3).has("intensity"), q);
        check(Math.abs(vo.dbl("duration") - 4) < 0.15, vo);   // angry's own speed-up isn't put on
        // the scene's recording is for the lines without one; a changed one marks the voice; a bad or lost one is said
        h.forget(); actor.forget();
        ok(v[2], JsonValue.obj("emotion_sample", feel, "lines", JsonValue.arr(line("Five", "emotion", "sad"))));
        check(reel(v[1]).get("clips").get(0).truthy("voice_remake"));
        ok(v[2] + "/voice", JsonValue.obj());
        check(actor.requests().isEmpty() && h.requests().get(0).dbl("emotion_sample") > 120000, h.requests());
        eq(Steps.post(v[2], JsonValue.obj("emotion_sample", 7)), 400);
        ok(v[2], JsonValue.obj("emotion_sample", "a-gone"));
        Http.Res lost = Http.call("POST", v[2] + "/voice", JsonValue.obj());
        check(lost.status() == 400 && lost.json().toString().contains("emotion"), lost);
        // a voice piece and a delivery's ▶ borrow one too
        h.forget(); actor.forget();
        ok(v[2] + "/voice-more/speak", JsonValue.obj("text", "Over here", "direction", "Call it out."));
        ok(v[2] + "/voice-more/speak", JsonValue.obj("text", "Over there", "emotion_sample", feel));
        ok("/api/deliveries/sample", JsonValue.obj("name", "sad", "project", v[0]));
        check(h.requests().size() == 3 && h.requests().stream().allMatch(x -> x.has("emotion_sample")) && actor.requests().size() == 2, h.requests(), actor.requests());
    }

    /** A model that acts some emotions only: the others keep the studio's sound (here its tempo, as the model takes no speed). */
    private static void unacted(Host h, List<JsonValue> made) {
        String[] v = video(h, null, made);
        ok(v[2], JsonValue.obj("lines", JsonValue.arr(line("Calm now", "emotion", "calm", "pause_after", 0))));
        JsonValue calm = ok(v[2] + "/voice", JsonValue.obj()).get("voice");
        JsonValue q = h.requests().get(0);
        check(!q.has("emotion") && !q.has("direction") && q.dbl("speed") < 1, q);
        check(calm.dbl("duration") > 1.05, calm);   // calm's studio tempo (0.92) made it longer
        h.forget();
        ok(v[2], JsonValue.obj("lines", JsonValue.arr(line("Sad now", "emotion", "sad", "pause_after", 0))));
        JsonValue sad = ok(v[2] + "/voice", JsonValue.obj()).get("voice");
        check(h.requests().get(0).is("emotion", "sad") && sad.dbl("duration") < 1.04, h.requests(), sad);   // acted: no sad tempo
        // (2027-01-02) a model that declares "fear" hears "fear", for an old scene's word and for frightened alike
        h.forget();
        ok(v[2], JsonValue.obj("lines", JsonValue.arr(line("Afraid", "emotion", "frightened", "pause_after", 0), line("Old", "emotion", "fear", "pause_after", 0))));
        ok(v[2] + "/voice", JsonValue.obj());
        check(h.requests().size() == 2 && h.requests().stream().allMatch(x -> x.is("emotion", "fear")), h.requests());
        // another language with its own list: calm is acted in Hindi, sad isn't
        h.forget();
        ok(v[2] + "/voice", JsonValue.obj("language", "hi"));
        check(!h.requests().get(0).has("emotion"), h.requests());
    }
}
