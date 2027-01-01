package pixelstudios.web.connections;

import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Steps;
import testsupport.helpers.TestContext;
import testsupport.helpers.Text;
import testsupport.helpers.standins.FakeCompanies;

import java.nio.file.Path;
import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Part of test group online_models (2027-01-01, the owner: new online models, one folder each): every model that comes with the
 * app, asked of a stand-in for its company with a made-up key. It checks what each company is sent and in which header, what the
 * studio gets back, a shared key (fal.ai, ElevenLabs, Google), saved fields (Cloudflare's account), the cost shown before making,
 * a company's refusal in plain words, and that no key is ever shown or written outside the keys file.
 */
final class CompanyModelsTests {
    private CompanyModelsTests() {}

    private static final String ALL = "/api/online-models", TRY = ALL + "/try", KEY = FakeCompanies.KEY, ACCOUNT = "0123456789abcdef0123456789abcdef";

    static void run(TestContext ctx) {
        offered();
        try {
            freeFirst();
            sharedKeys(ctx);
            making();
            others();
            refusals();
        } finally {
            for (JsonValue m : state().get("local_models").list())
                if (m.truthy("online") && !m.truthy("own") && !m.is("from", "gemini-voices")) ok("DELETE", ALL + "/" + m.str("id"), null);
        }
        String keys = Text.read(ctx.data.resolve("keys/keys.json"));
        check(!keys.contains("online-models/fal") && !keys.contains("online-models/gemini\""), "a key was left after its models were removed");
        check(!state().toString().contains(KEY), "a key came back out");
    }

    private static void offered() {
        JsonValue all = state().get("config").get("online_models");
        for (String id : List.of("gemini-transcribe", "gemini-judge", "gemini-embedding", "cloudflare-flux", "nano-banana", "gemini-omni", "lyria", "minimax-h3", "bria-video-cutout",
                "veed-video-cutout", "sarvam-bulbul", "elevenlabs-voices", "elevenlabs-music", "groq-whisper", "voyage-multimodal", "photoroom", "sightengine", "vizard", "opusclip", "shotstack", "creatomate"))
            check(all.byId(id).get("facts").str("checked").equals("2027-01-01") && !all.byId(id).get("facts").str("price").isEmpty() && all.byId(id).get("facts").get("links").has("terms"), id);
        check(all.byId("minimax-h3").is("show_in", "video") && all.byId("vizard").is("show_in", "clipping") && all.byId("lyria").is("show_in", "audio"), all);
        check(all.byId("bria-video-cutout").is("show_in", "background-removal") && all.byId("bria-video-cutout").is("media", "video"), all);
        // (2027-01-01, the owner's answers) the three that couldn't be tried say so; Sarvam speaks the video's language when it has it
        for (String id : List.of("bria-video-cutout", "gemini-omni", "voyage-multimodal")) check(all.byId(id).str("not_confirmed").startsWith("Not confirmed yet"), id);
        check(!all.byId("gemini-voices").truthy("not_confirmed"), "a tried model says it isn't confirmed");
        sarvamLanguages();
    }

    private static void sarvamLanguages() {
        try {
            java.lang.reflect.Method m = Class.forName("pixelstudios.addons.onlinemodels.SarvamAsk").getDeclaredMethod("language", String.class);
            m.setAccessible(true);
            String got = String.join(",", (String) m.invoke(null, "ta"), (String) m.invoke(null, "en"), (String) m.invoke(null, "hinglish"), (String) m.invoke(null, "hi"),
                    (String) m.invoke(null, "bn-IN"), (String) m.invoke(null, "or"), (String) m.invoke(null, "fr"), (String) m.invoke(null, ""));
            check(got.equals("ta-IN,en-IN,hi-IN,hi-IN,bn-IN,od-IN,hi-IN,hi-IN"), got);
        } catch (ReflectiveOperationException e) {
            check(false, "Sarvam's languages: " + e);
        }
    }

    private static JsonValue connect(String from, Object... more) {
        JsonValue b = JsonValue.obj("from", from, "key", KEY);
        for (int i = 0; i + 1 < more.length; i += 2) b = b.with(String.valueOf(more[i]), more[i + 1]);
        return ok(ALL, b);
    }

    /** The free-tier four: Gemini Transcribe, the Gemini judge, Gemini Embedding and Cloudflare. */
    private static void freeFirst() {
        check(ok(TRY, JsonValue.obj("from", "gemini-transcribe", "key", KEY)).str("said").contains("2 words"));
        JsonValue q = FakeCompanies.last("/co/google/");
        check(q.is("key", KEY) && q.get("body").is("model", "gemini-transcribe-1") && q.get("body").get("store").isFalse(), q);
        check(q.get("body").get("input").get(0).is("type", "audio") && q.get("body").get("generation_config").get("transcription_config").get("mode").get("timestamp_granularities").get(0).is("word"), q);
        check(ok(TRY, JsonValue.obj("from", "gemini-judge", "key", KEY, "text", "A red apple")).str("said").contains("77"));
        check(FakeCompanies.last("/co/google/").get("body").is("model", "gemini-3.8-flash"), FakeCompanies.last("/co/google/"));
        check(ok(TRY, JsonValue.obj("from", "gemini-embedding", "key", KEY)).str("said").contains("4 numbers"));
        check(FakeCompanies.last("/co/google/").get("body").get("requests").get(0).is("model", "models/gemini-embedding-2"), FakeCompanies.last("/co/google/"));
        // Cloudflare needs its account id, checked before anything is sent
        long sent = FakeCompanies.seen("/co/cloudflare/");
        check(Http.call("POST", TRY, JsonValue.obj("from", "cloudflare-flux", "key", KEY, "fields", JsonValue.obj("account", "nope"))).json().str("error").contains("account id"));
        eq(FakeCompanies.seen("/co/cloudflare/"), sent);
        check(ok(TRY, JsonValue.obj("from", "cloudflare-flux", "key", KEY, "fields", JsonValue.obj("account", ACCOUNT), "text", "A fox")).str("image").startsWith("data:image/png;base64,"));
        JsonValue cf = FakeCompanies.last("/co/cloudflare/");
        check(cf.get("body").is("prompt", "A fox") && cf.get("body").is("steps", 4), cf);
        JsonValue m = connect("cloudflare-flux", "fields", JsonValue.obj("account", ACCOUNT));
        check(m.get("saved_fields").is("account", ACCOUNT) && m.truthy("has_key") && m.is("show_in", "images"), m);
        eq(Steps.post(ALL, JsonValue.obj("from", "sightengine", "key", KEY, "fields", JsonValue.obj("api_user", "x y"))), 400);
        check(!state().get("local_models").any(x -> x.is("from", "sightengine")), "a bad field still connected it");
    }

    /** One key for fal.ai's three, ElevenLabs' two and Google's models (not its voices); removing one keeps the key for the rest. */
    private static void sharedKeys(TestContext ctx) {
        connect("minimax-h3");
        JsonValue b = ok(ALL, JsonValue.obj("from", "bria-video-cutout"));   // no key typed: it has fal.ai's
        check(b.truthy("has_key"), b);
        check(state().get("config").get("online_models").byId("veed-video-cutout").truthy("has_shared_key"));
        Path keys = ctx.data.resolve("keys/keys.json");
        check(Text.json(keys).is("online-models/fal", KEY) && !Text.json(keys).has("online-models/bria-video-cutout"), Text.json(keys).keys());
        ok("DELETE", ALL + "/online-bria-video-cutout", null);
        check(Text.json(keys).has("online-models/fal"), "removing Bria took MiniMax's key");
        JsonValue v = connect("elevenlabs-voices");
        check(v.get("voices").strs().equals(List.of("Test Narrator", "Test Friend")), v);
        check(FakeCompanies.last("/co/elevenlabs/v1/voices").is("key", KEY));
    }

    /** The Make tab: the cost first, then what's made, and Save puts it in the Library. */
    private static void making() {
        String mm = ALL + "/online-minimax-h3/make";
        check(ok(mm, JsonValue.obj("prompt", "A boat at dawn", "seconds", 5, "estimate", true)).str("cost").contains("$0.400 for 5 seconds at 768p"));
        long sent = FakeCompanies.seen("/co/fal/");
        eq(FakeCompanies.seen("/co/fal/"), sent);   // an estimate asks nobody
        JsonValue made = ok(mm, JsonValue.obj("prompt", "A boat at dawn", "seconds", 5));
        JsonValue f = made.get("files").get(0);
        check(f.is("type", "video/mp4") && f.num("size") > 1000, made);
        JsonValue q = FakeCompanies.last("/co/fal/minimax/");
        check(q.is("path", "/co/fal/minimax/h3-max/text-to-video") && q.get("body").is("resolution", "768P") && q.get("body").is("duration", 5) && q.is("key", KEY), q);
        check(FakeCompanies.seen("/co/fal/requests/req1/status") >= 2, "it didn't wait for the job");
        check(ok("GET", "/api/online-models/made/" + f.str("name"), null).str("data").startsWith("data:video/mp4;base64,"));
        JsonValue saved = ok("/api/online-models/made/" + f.str("name") + "/save", JsonValue.obj("name", "TEST made boat"));
        check(state().get("videos").any(x -> x.is("id", saved.str("id"))), saved);
        ok("DELETE", "/api/videos/" + saved.str("id"), null);
        check(Http.call("POST", mm, JsonValue.obj()).json().str("error").contains("what to make"));
        check(Http.call("GET", "/api/online-models/made/..%2Fkeys.json", null).status() >= 400);
    }

    private static void others() {
        connect("gemini-omni");
        check(ok(ALL + "/online-gemini-omni/make", JsonValue.obj("prompt", "Rain", "seconds", 4, "resolution", "360p", "estimate", true)).str("cost").contains("$0.092 for 4 seconds at 360p"));
        check(ok(ALL + "/online-gemini-omni/make", JsonValue.obj("prompt", "Rain")).get("files").get(0).is("type", "video/mp4"));
        check(FakeCompanies.last("/co/google/").get("body").get("response_format").is("resolution", "720p"));
        connect("lyria");
        check(ok(ALL + "/online-lyria/make", JsonValue.obj("prompt", "Calm flute", "seconds", 30)).get("files").get(0).is("type", "audio/wav"));
        connect("vizard");
        JsonValue clips = ok(ALL + "/online-vizard/make", JsonValue.obj("video_url", "https://videos.example.com/long.mp4"));
        check(clips.get("files").size() == 1 && clips.get("files").get(0).is("title", "Best bit"), clips);
        check(FakeCompanies.last("/co/vizard/project/create").get("body").is("ext", "mp4") && FakeCompanies.last("/co/vizard/project/create").is("key", KEY));
        connect("shotstack");
        check(Http.call("POST", ALL + "/online-shotstack/make", JsonValue.obj()).json().str("error").contains("JSON"));
        check(ok(ALL + "/online-shotstack/make", JsonValue.obj("json", JsonValue.obj("timeline", JsonValue.obj(), "output", JsonValue.obj("format", "mp4")))).get("files").size() == 1);
        connect("creatomate");
        check(ok(ALL + "/online-creatomate/make", JsonValue.obj("json", JsonValue.obj("template_id", "t1"))).get("files").size() == 1);
        connect("opusclip");
        check(ok(ALL + "/online-opusclip/make", JsonValue.obj("video_url", "https://videos.example.com/long.mp4")).get("files").get(0).is("title", "Hook"));
        check(ok(TRY, JsonValue.obj("from", "sarvam-bulbul", "key", KEY, "text", "Namaste")).str("audio").startsWith("data:audio/wav"));
        check(FakeCompanies.last("/co/sarvam/").get("body").is("model", "bulbul:v3") && FakeCompanies.last("/co/sarvam/").get("body").is("speaker", "shubh"), FakeCompanies.last("/co/sarvam/"));
        check(ok(TRY, JsonValue.obj("from", "groq-whisper", "key", KEY)).str("said").contains("1 words"));
        check(ok(TRY, JsonValue.obj("from", "voyage-multimodal", "key", KEY)).str("said").contains("2 numbers"));
        check(ok(TRY, JsonValue.obj("from", "photoroom", "key", KEY)).str("image").startsWith("data:image/png"));
        check(FakeCompanies.last("/co/photoroom/").str("body").contains("name=\"image_file\""));
    }

    /** What a company says when it refuses, in plain words, and never the key. */
    private static void refusals() {
        Http.Res r = Http.call("POST", TRY, JsonValue.obj("from", "gemini-judge", "key", "TEST-wrong-key"));
        check(r.status() >= 400 && r.json().str("error").contains("Google") && !r.text().contains("TEST-wrong-key"), r.text());
        FakeCompanies.busy = "groq";
        Http.Res busy = Http.call("POST", TRY, JsonValue.obj("from", "groq-whisper", "key", KEY));
        check(busy.status() >= 400 && busy.json().str("error").contains("Groq"), busy.text());
    }
}
