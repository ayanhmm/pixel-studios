package addontests.autopilot;

import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Text;
import testsupport.helpers.JsonValue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: autopilot. Its first steps are here; AutopilotMaking, ...Rules, ...Catalog and ...Limits carry on. */
final class AutopilotTests {
    private AutopilotTests() {}

    private static final String PROVIDERS = "/api/autopilot/providers";

    /** The providers the group added, and the file their keys are in. */
    record Providers(JsonValue loc, JsonValue paid, JsonValue gem, Path keys) {}

    private static JsonValue provider(String name, String style, String url) { return JsonValue.obj("name", name, "style", style, "url", url); }

    private static JsonValue jobs(String talking, String second, String writing) {
        JsonValue t = second == null ? JsonValue.arr(talking) : JsonValue.arr(talking, second);
        return JsonValue.obj("jobs", JsonValue.obj("talking", t, "writing", JsonValue.arr(writing)));
    }

    /**
     * Auto-pilot (2026-12-08): providers (keys go in, never out), Test and model lists, the tool loop in all three API
     * shapes, a limit moving to the next model with a note, the paid-model question, Ask me / Never permissions, caps,
     * drafts → a made video, a build handed to an open page (claimed once), a denied delete, Revert, rename and delete.
     */
    static void autopilot(TestContext ctx) throws IOException {
        if (!Api.addonThere("agent-autopilot")) return;
        FakeLlm.start();
        // (2026-12-16) the older parts ask the first model of a job at every step (no staying on a fallback); AutopilotMemoryTests sets its own cooldown
        Path cfg = ctx.data.resolve("configs/addons/agent autopilot/memory.json");
        try { Files.createDirectories(cfg.getParent()); Files.writeString(cfg, "{\"sticky_cooldown_seconds\": 0, \"failed_provider_rest_seconds\": 1}"); } catch (IOException e) { throw new AssertionError(e); }
        overview(ctx);
        Providers p = providers(ctx);
        String first = openaiShape();
        paidModel(p, first);
        severalKeys(p);
        geminiShape(p, first);
        AutopilotMaking.makingAVideo(ctx.tmp().resolve("ov.mp3"));
        AutopilotEfficiency.efficiency();   // (2026-12-17) guides for the writer, cards in one call, build hints, steps, undo
        AutopilotWarningsTests.warnings();
        AutopilotRules.Made made = AutopilotRules.rulesAndReviews(p.gem());
        AutopilotCatalog.catalogAndDrafts(made.cid(), made.still());
        AutopilotFixes.fixes(made.cid());
        AutopilotMeaning.byMeaning(ctx, made.cid());
        AutopilotLimits.cardsAndLimits(made.cid(), made.loc2(), p);
        AutopilotMemoryTests.memory(ctx);   // (2026-12-16) model memory: last, with its own provider
    }

    private static void overview(TestContext ctx) {
        JsonValue st0 = Api.get("/api/autopilot");
        check(st0.truthy("presets") && st0.get("presets").all(p -> p.str("url").startsWith("https://") || p.str("url").startsWith("http://127.0.0.1")), st0.get("presets"));
        Map<String, String> expected = new LinkedHashMap<>();
        for (String k : List.of("reading", "guides", "pictures", "drafting", "creating", "scenes", "images", "drawing", "templates", "movements", "voices", "sounds", "film", "watermarks",
                "characters3d", "ideas", "reviews", "props3d", "blocky", "look3d", "workflows", "debugging", "issues", "testing")) expected.put(k, "allowed");
        for (String k : List.of("building", "localmodels", "instructions", "packs", "deleting")) expected.put(k, "ask");
        for (String k : List.of("publishing", "settings")) expected.put(k, "never");
        Map<String, String> defaults = new LinkedHashMap<>();
        for (JsonValue g : st0.get("groups")) defaults.put(g.str("id"), g.str("default"));
        eq(JsonValue.of(defaults), expected, st0.get("groups"));
        // (2026-12-09) each group's tools come from its own folder (user-accessible-functionalities/…): every group but settings has
        // one (settings, sign-ins and backups stay the owner's: the page says to contact the app administrator), and every tool
        // belongs to an installed group
        Set<String> have = Set.copyOf(st0.get("groups").filter(g -> g.truthy("installed")).stream().map(g -> g.str("id")).toList());
        Set<String> allButSettings = Support.set(st0.get("groups"), "id");
        allButSettings.remove("settings");
        check(have.equals(allButSettings), have);
        check(st0.get("groups").all(g -> g.truthy("what")), "every group says what it lets Auto-pilot do (its ? on the page)");
        List<String> names = st0.get("tools").strs("name");
        check(st0.get("tools").filter(t -> !t.str("name").equals("load_tools")).stream().allMatch(t -> have.contains(t.str("group")))
                && names.size() == Set.copyOf(names).size() && names.size() >= 100, names);
        check(names.contains("load_tools"), "a chat loads the groups it needs (2026-12-09)");
        check(st0.get("tools").all(t -> t.truthy("description")), "every tool has its ? text");
        check(st0.get("hidden_page").get("on").isTrue(), st0.get("hidden_page"));
        ok(AutopilotChats.SETTINGS, JsonValue.obj("hidden_page", false));   // the tests hand page jobs over themselves: no hidden Chrome
        check(!st0.has("not_yet"));
        check(st0.str("data").contains(ctx.data.toString()), "Auto-pilot keeps its files in the test's data folder");
    }

    private static Providers providers(TestContext ctx) {
        // bad providers are refused
        for (JsonValue bad : List.of(provider("", "openai", "https://x.test/v1"), provider("X", "cobol", "https://x.test/v1"), provider("X", "openai", "http://x.test/v1")))
            check(Support.status("POST", PROVIDERS, bad) == 400, bad);
        // a local one (no key, never paid) and a "paid online" one in the Anthropic shape
        String local = "http://127.0.0.1:" + TestEnvironment.AP_LOCAL;
        JsonValue loc = ok(PROVIDERS, provider("Here", "openai", local + "/v1").with("plan", "paid", "models", JsonValue.arr(JsonValue.obj("id", "fake-small")))).get("provider");
        eq(loc.str("plan"), "local", loc);
        JsonValue t = ok(PROVIDERS + "/" + loc.str("id") + "/test", JsonValue.obj());
        check(t.truthy("ok") && t.str("preview").equals("OK"), t);
        eq(ok(PROVIDERS + "/" + loc.str("id") + "/models", JsonValue.obj()).get("models"), List.of("fake-small", "fake-big"));
        JsonValue paid = ok(PROVIDERS, provider("Far", "anthropic", "http://127.0.0.1:" + TestEnvironment.AP_REMOTE + "/v1").with("plan", "paid", "models", JsonValue.arr(JsonValue.obj("id", "fake-c")))).get("provider");
        eq(paid.str("plan"), "paid", paid);
        String far = PROVIDERS + "/" + paid.str("id");
        check(Support.status("POST", far + "/test", JsonValue.obj()) == 400, "no key yet: Test says to paste one");
        ok(far + "/key", JsonValue.obj("key", "sk-test-SECRET-123"));
        // a provider that echoes the key in its error: the key never reaches the page, the chat or the saved test
        AutopilotChats.remote(JsonValue.obj("status", 401, "body", JsonValue.obj("error", JsonValue.obj("message", "Incorrect API key provided: sk-test-SECRET-123 (Bearer sk-test-SECRET-123)"))));
        t = ok(far + "/test", JsonValue.obj());
        check(!t.truthy("ok") && !t.toString().contains("SECRET") && t.str("error").contains("Incorrect API key") && t.str("error").contains("•••"), t);
        String full = Api.get("/api/autopilot").toString();
        check(!full.contains("SECRET") && full.contains("\"has_key\": true"), "the key is never sent back");
        // (2027-01-01) every connection's key is in the studio's one keys file, under autopilot/<provider>
        Path keys = ctx.data.resolve("keys/keys.json");
        check(testsupport.helpers.FileModes.ownerOnly(keys), "only the owner may open the keys");
        check(Text.read(keys).contains("\"autopilot/" + paid.str("id") + "\"") && !Files.exists(Path.of(Api.get("/api/autopilot").str("data")).resolve("keys.json")), "the key is kept with the others");
        JsonValue gem = ok(PROVIDERS, provider("Gem", "gemini", local + "/v1beta").with("models", JsonValue.arr(JsonValue.obj("id", "fake-gem")))).get("provider");
        String small = loc.str("id") + "/fake-small";
        ok(AutopilotChats.SETTINGS, jobs(small, paid.str("id") + "/fake-c", small));
        check(Support.status("POST", AutopilotChats.SETTINGS, JsonValue.obj("permissions", JsonValue.obj("nonsense", "allowed"))) == 400);
        check(Support.status("POST", AutopilotChats.SETTINGS, JsonValue.obj("permissions", JsonValue.obj("reading", "maybe"))) == 400);
        return new Providers(loc, paid, gem, keys);
    }

    /** 1. a tool, then an answer (OpenAI shape): the tool's result goes back to the model. Gives the chat's id. */
    private static String openaiShape() {
        AutopilotChats.local(AutopilotChats.use("studio_overview", JsonValue.obj()), AutopilotChats.say("Three projects."));
        JsonValue c = AutopilotChats.chat("What's in my studio?");
        String cid = c.str("id");   // (its tool calls were made by an OpenAI-shape model)
        List<JsonValue> log = AutopilotChats.localLog();
        check(c.str("state").equals("done") && log.size() == 2 && log.get(1).get("body").get("messages").get(-1).str("role").equals("tool"), c, log.size());
        check(c.get("log").any(x -> x.str("kind").equals("step") && x.str("tool").equals("studio_overview") && x.truthy("ok")) && AutopilotChats.lastEntry(c).str("text").equals("Three projects."));
        JsonValue headers = log.get(0).get("headers");
        check(!headers.has("authorization") || !headers.str("authorization").contains("SECRET"), "the paid key never goes to another provider");
        JsonValue first = log.get(0).get("body");
        check(first.toString().contains("- building") && first.get("tools").any(t -> t.get("function").str("name").equals("load_tools")), "Ask me groups can be loaded (More tools)");
        long since = c.num("log_n");
        check(Api.get(AutopilotChats.CHATS + "/" + cid + "?since=" + since).get("log").is(JsonValue.arr()), "since: only newer entries");
        return cid;
    }

    /**
     * 2. a limit on the local one: it rests, the next is paid → asked first; allowed once → answered with the key
     * (a rest longer than the router's short wait, 11 min, so "paid: Never" below stops instead of waiting).
     */
    private static void paidModel(Providers p, String cid) {
        AutopilotChats.local(AutopilotChats.limited("900"));
        AutopilotChats.remote(AutopilotChats.say("From far away."));
        JsonValue c = AutopilotChats.message(cid, "hello");
        check(c.str("state").equals("waiting") && AutopilotChats.open(c).get(0).str("kind").equals("paid"), c);
        ok(AutopilotChats.CHATS + "/" + cid + "/answer", JsonValue.obj("approval", AutopilotChats.open(c).get(0).str("id"), "how", "once"));
        c = AutopilotChats.await(cid);
        List<JsonValue> far = AutopilotChats.remoteLog();
        check(AutopilotChats.lastEntry(c).str("text").equals("From far away.") && far.get(0).get("headers").str("x-api-key").equals("sk-test-SECRET-123") && far.get(0).str("path").endsWith("/messages"),
                c.get("log"), far);
        String small = p.loc().str("id") + "/fake-small";
        JsonValue out = Api.get("/api/autopilot/usage").get("outlook").find(o -> o.str("pm").equals(small));
        check(out.truthy("resting_until"), out);
        // paid: Never → no paid model, the chat stops saying so
        ok(AutopilotChats.SETTINGS, JsonValue.obj("paid", "never"));
        c = AutopilotChats.message(cid, "again");
        check(List.of("failed", "stopped").contains(c.str("state")) && AutopilotChats.remoteLog().size() <= 1, c.get("log"));
        ok(AutopilotChats.SETTINGS, JsonValue.obj("paid", "ask"));
    }

    /** Several keys per provider: added, counted (never shown), one removed by its number; the router uses them in turn. */
    private static void severalKeys(Providers p) {
        String paid = p.paid().str("id"), kb = PROVIDERS + "/" + paid + "/key";
        JsonValue r = ok(kb, JsonValue.obj("key", "sk-test-SECOND-456", "add", true));
        check(r.num("key_count") == 2, r);
        check(ok(kb, JsonValue.obj("key", "sk-test-SECOND-456", "add", true)).num("key_count") == 2, "the same key twice is one");
        JsonValue st = Api.get("/api/autopilot");
        JsonValue pv = st.get("providers").byId(paid);
        check(pv.num("key_count") == 2 && !st.toString().contains("SECOND"), "keys are counted, never sent");
        AutopilotChats.remote(AutopilotChats.limited("900"), AutopilotChats.say("From the second key."));
        JsonValue t = ok(PROVIDERS + "/" + paid + "/test", JsonValue.obj());
        check(t.truthy("ok") && AutopilotChats.remoteLog().get(1).get("headers").str("x-api-key").equals("sk-test-SECOND-456"), "a limited key hands over to the next");
        check(ok(kb, JsonValue.obj("remove", 1)).num("key_count") == 1);
        // order by recent success: a setting; learned "can't use tools" rests a model for jobs that need tools
        check(ok(AutopilotChats.SETTINGS, JsonValue.obj("auto_rank", true)).get("settings").get("auto_rank").isTrue());
        ok(AutopilotChats.SETTINGS, JsonValue.obj("auto_rank", false));
    }

    /** 3. Gemini shape on a fresh chat (the local one still rests: its own job list). */
    private static void geminiShape(Providers p, String first) {
        String gem = p.gem().str("id") + "/fake-gem";
        ok(AutopilotChats.SETTINGS, jobs(gem, null, gem));
        AutopilotChats.local(AutopilotChats.use("search_catalog", JsonValue.obj("query", "cat")), AutopilotChats.say("No cats."));
        JsonValue c = AutopilotChats.chat("Any cats?");
        List<JsonValue> g = AutopilotChats.localLog();
        check(AutopilotChats.lastEntry(c).str("text").equals("No cats.") && g.get(0).str("path").contains(":generateContent")
                && g.get(1).get("body").get("contents").any(m -> m.get("parts").any(part -> part.has("functionResponse"))), Support.last(g).get("body").get("contents").get(-1));
        // (2026-12-09, found testing Google AI Studio) a chat moving to a Gemini model sends the earlier model's calls with the
        // placeholder thought signature Google documents (else: "Function call is missing a thought_signature")
        AutopilotChats.local(AutopilotChats.say("Still here."));
        AutopilotChats.message(first, "and now?");
        List<JsonValue> calls = new java.util.ArrayList<>();
        for (JsonValue m : AutopilotChats.body(0).get("contents"))
            for (JsonValue part : m.get("parts"))
                if (part.has("functionCall")) calls.add(part);
        check(!calls.isEmpty() && calls.get(0).opt("thoughtSignature").is("skip_thought_signature_validator"), calls);
    }
}
