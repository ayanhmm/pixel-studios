package addontests.autopilot;

import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Part of the autopilot group, model memory (2026-12-16): the steady start of every request (and that loading tools doesn't change
 * it), the provider's memory mode, a saved copy made once and reused, one that expires or is dead or isn't offered, memory kept per
 * model, a chat staying on the model it fell back to until the cooldown is over, the shortened history and the note on a switch.
 */
final class AutopilotMemoryTests {
    private AutopilotMemoryTests() {}

    private static final String PROVIDERS = "/api/autopilot/providers";
    private static final int PORT = TestEnvironment.AP_LOCAL;

    private static List<JsonValue> gen() { return AutopilotChats.localLog().stream().filter(x -> x.str("path").contains(":generateContent")).map(x -> x.get("body")).toList(); }
    private static List<JsonValue> raw() { return AutopilotChats.localLog(); }
    private static List<JsonValue> creates() { return AutopilotChats.localLog().stream().filter(x -> x.str("path").endsWith("/cachedContents")).toList(); }
    private static String model(JsonValue request) { return request.str("path").replaceAll(".*/models/([^:]*):.*", "$1"); }
    private static List<String> tools(JsonValue body) { return body.has("tools") ? body.get("tools").get(0).get("functionDeclarations").strs("name") : List.of(); }

    /** The conversation as sent (each step's request starts with the one before it). */
    private static List<String> history(JsonValue body) {
        List<String> out = new ArrayList<>();
        for (JsonValue c : body.get("contents")) {
            out.add(c.toString());
        }
        return out;
    }

    private static JsonValue save(JsonValue prov, String memory) {
        return ok(PROVIDERS, JsonValue.obj("id", prov.str("id"), "name", "MemG", "style", "gemini", "url", "http://127.0.0.1:" + PORT + "/v1beta", "memory", memory,
                "models", JsonValue.arr(JsonValue.obj("id", "fake-gem"), JsonValue.obj("id", "fake-gem2")))).get("provider");
    }

    private static void jobs(String... pms) { ok(AutopilotChats.SETTINGS, JsonValue.obj("jobs", JsonValue.obj("talking", JsonValue.arr((Object[]) pms), "writing", JsonValue.arr((Object[]) pms)))); }

    private static JsonValue search(String q) { return AutopilotChats.use("search_catalog", JsonValue.obj("query", q)); }

    static void memory(TestContext ctx) throws IOException {
        JsonValue prov = ok(PROVIDERS, JsonValue.obj("name", "MemG", "style", "gemini", "url", "http://127.0.0.1:" + PORT + "/v1beta", "models", JsonValue.arr(JsonValue.obj("id", "fake-gem"), JsonValue.obj("id", "fake-gem2")))).get("provider");
        String id = prov.str("id"), g1 = id + "/fake-gem", g2 = id + "/fake-gem2";
        eq(prov.str("memory"), "none", "a provider remembers nothing unless the owner says so");
        check(Support.status("POST", PROVIDERS, JsonValue.obj("name", "X", "style", "gemini", "url", "http://127.0.0.1:" + PORT, "memory", "server")) == 400, "server memory isn't built");
        check(Support.status("POST", PROVIDERS, JsonValue.obj("name", "X", "style", "openai", "url", "http://127.0.0.1:" + PORT, "memory", "explicit")) == 400, "a saved copy is for Gemini only");
        jobs(g1);
        Path cfg = ctx.data.resolve("configs/addons/agent autopilot/memory.json");
        try {
            stableStart(g1);
            writingStart(g1);
            save(prov, "prefix");
            eq(Api.get("/api/autopilot").get("providers").byId(id).str("memory"), "prefix");
            explicit(prov);
            overrides(prov, g1);
            Files.createDirectories(cfg.getParent());
            Files.writeString(cfg, "{\"sticky_cooldown_seconds\": 5}");
            switching(prov, g1, g2);
        } finally {
            Files.deleteIfExists(cfg);
            FakeLlm.cacheBehaviour(PORT, 0, 0);
            Api.delete(PROVIDERS + "/" + id);
        }
    }

    /** The same start in every step of a chat, and loading a group of tools changes nothing before the history. */
    private static void stableStart(String g1) {
        AutopilotChats.local(AutopilotChats.use("studio_overview", JsonValue.obj()), search("cat"), AutopilotChats.use("load_tools", JsonValue.obj("groups", JsonValue.arr("scenes"))), search("dog"), AutopilotChats.say("Done."));
        JsonValue c = AutopilotChats.chat("Look around");
        List<JsonValue> g = gen();
        eq(g.size(), 5, c.get("log"));
        String sys = g.get(0).get("systemInstruction").toString();
        for (JsonValue b : g) eq(b.get("systemInstruction").toString(), sys, "the standing instructions are the same at every step");
        int how = sys.indexOf("How to work"), today = sys.indexOf("Today is"), more = sys.indexOf("# More tools");
        check(how >= 0 && today > how && more > today && !sys.contains("(loaded)"), "what changes (the date, the tools to load) comes last: " + how + " " + today + " " + more);
        List<String> t3 = tools(g.get(2));
        eq(tools(g.get(0)), t3, "the same tool definitions before and after the model asked for more");
        List<String> t4 = tools(g.get(3));
        check(t4.size() > t3.size() && t4.subList(0, t3.size()).equals(t3), "loading adds tools after the ones it had: " + t3.size() + " → " + t4.size());
        eq(tools(g.get(4)), t4);
        for (int i = 0; i < 4; i++)
            eq(g.get(0).get("tools").get(0).get("functionDeclarations").get(0).toString(), g.get(i).get("tools").get(0).get("functionDeclarations").get(0).toString(), "a definition is byte for byte the same");
        List<String> first = history(g.get(0));
        for (int i = 1; i < g.size(); i++) {
            List<String> h = history(g.get(i)), before = history(g.get(i - 1));
            check(h.size() > before.size() - 1 && h.subList(0, before.size() - 1).equals(before.subList(0, before.size() - 1)), "the history only grows at its end (step " + (i + 1) + ")");
            check(h.get(0).equals(first.get(0)), "the owner's message stays first");
        }
        Api.delete(AutopilotChats.CHATS + "/" + c.str("id"));
    }

    /** Writing a video document: the format first, the owner's instructions after, the brief last; the same for every draft. */
    private static void writingStart(String g1) {
        JsonValue doc = JsonValue.obj("title", "Sea", "scenes", JsonValue.arr(JsonValue.obj("prompt", "waves")));
        AutopilotChats.local(AutopilotMaking.write("ZZBRIEFONE sea"), AutopilotChats.say(doc.toString()), AutopilotMaking.write("ZZBRIEFTWO sky"), AutopilotChats.say(doc.toString()), AutopilotChats.say("Both drafted."));
        JsonValue c = AutopilotChats.chat("Write two");
        List<JsonValue> w = gen().stream().filter(b -> b.opt("systemInstruction").truthy() && b.get("systemInstruction").toString().contains("You write Pixel Studios video documents")).toList();
        check(w.size() >= 2, w.size(), c.get("log"));
        String s1 = w.get(0).get("systemInstruction").toString();
        eq(w.get(1).get("systemInstruction").toString(), s1, "the writing model's instructions don't depend on the brief");
        int fmt = s1.indexOf("=== video-json.md ==="), rules = s1.indexOf("=== rules.md ==="), owner = s1.indexOf("The owner's instructions");
        check(fmt > 0 && rules > fmt && owner > rules, "the format (video-json.md, then rules.md) comes first, the owner's instructions after: " + fmt + " " + rules + " " + owner);
        check(!s1.contains("ZZBRIEF") && !s1.contains("The studio's resources"), "no brief and no list that depends on it in the standing text");
        String user1 = w.get(0).get("contents").get(-1).toString();
        check(user1.contains("ZZBRIEFONE") && w.get(1).get("contents").get(-1).toString().contains("ZZBRIEFTWO") && user1.indexOf("The studio's resources") < user1.indexOf("ZZBRIEFONE"), "the resources, then the brief");
        Api.delete(AutopilotChats.CHATS + "/" + c.str("id"));
    }

    /** A saved copy (explicit): made once for the chat, reused, replaced when it expires, dropped when dead, not asked for when not offered. */
    private static void explicit(JsonValue prov) {
        String id = prov.str("id"), g1 = id + "/fake-gem";
        save(prov, "explicit");
        AutopilotChats.local(search("cat"), search("dog"), AutopilotChats.say("Done."));
        JsonValue c = AutopilotChats.chat("Look around");
        String cid = c.str("id");
        List<JsonValue> made = creates(), g = gen();
        eq(made.size(), 1, "one saved copy for the chat");
        JsonValue body = made.get(0).get("body");
        check(body.str("model").equals("models/fake-gem") && body.str("ttl").endsWith("s") && body.has("systemInstruction") && body.get("tools").get(0).get("functionDeclarations").size() > 5, body.keys());
        String handle = g.get(0).str("cachedContent");
        check(handle.startsWith("cachedContents/fake-") && g.stream().allMatch(b -> b.str("cachedContent").equals(handle) && !b.has("systemInstruction") && !b.has("tools")), "every step sends the handle, not the instructions and tools");
        check(g.get(2).get("contents").size() == 5, "and the history after it");
        check(c.get("log").any(x -> x.str("kind").equals("note") && x.str("text").contains("of") && x.str("text").contains("input tokens came from")), "the cached share is shown");
        if (c.has("memory")) check(c.get("memory").get("records").has(g1 + "|talking") && c.get("memory").get("records").get(g1 + "|talking").str("handle").equals(handle), c.get("memory"));
        AutopilotChats.local(AutopilotChats.say("Again."));
        c = AutopilotChats.message(cid, "once more");
        eq(creates().size(), 0, "the next message reuses it");
        eq(gen().get(0).str("cachedContent"), handle);
        // dead on Google's side: the full request goes, nothing is said, and the next step makes a new one
        FakeLlm.killCaches(PORT, List.of(handle));
        AutopilotChats.local(AutopilotChats.say("Third."));
        c = AutopilotChats.message(cid, "and again");
        List<JsonValue> all = raw();
        check(c.str("state").equals("done") && all.size() == 2 && all.get(0).get("body").has("cachedContent") && !all.get(1).get("body").has("cachedContent") && all.get(1).get("body").has("systemInstruction"), all.size(), c.get("log"));
        check(!c.get("log").any(x -> x.str("kind").equals("error") || x.str("kind").equals("switch")) && AutopilotChats.lastEntry(c).str("text").equals("Third."), "the owner isn't told: " + c.get("log"));
        AutopilotChats.local(AutopilotChats.say("Fourth."));
        AutopilotChats.message(cid, "again");
        check(creates().size() == 1 && !gen().get(0).str("cachedContent").equals(handle), "a new copy afterwards");
        Api.delete(AutopilotChats.CHATS + "/" + cid);
        // it expires (here: lives 10 s, under the 30 s kept as margin): a new one each step, the answers the same
        FakeLlm.cacheBehaviour(PORT, 0, 10);
        AutopilotChats.local(search("cat"), AutopilotChats.say("Done."));
        c = AutopilotChats.chat("short lived");
        eq(creates().size(), 2, "an expired copy is made again");
        eq(AutopilotChats.lastEntry(c).str("text"), "Done.");
        Api.delete(AutopilotChats.CHATS + "/" + c.str("id"));
        // not offered (the plan, or too small): asked once, then everything is sent
        FakeLlm.cacheBehaviour(PORT, 400, 0);
        AutopilotChats.local(search("cat"), search("dog"), AutopilotChats.say("Done."));
        c = AutopilotChats.chat("no copies");
        check(creates().size() == 1 && gen().size() == 3 && gen().stream().noneMatch(b -> b.has("cachedContent")) && gen().stream().allMatch(b -> b.has("systemInstruction")), creates().size());
        check(c.str("state").equals("done") && !c.get("log").any(x -> x.str("kind").equals("error")), c.get("log"));
        FakeLlm.cacheBehaviour(PORT, 0, 0);
        Api.delete(AutopilotChats.CHATS + "/" + c.str("id"));
    }

    private static void withModels(JsonValue prov, String memory, String own) {
        JsonValue m1 = JsonValue.obj("id", "fake-gem");
        if (own != null) m1.put("memory", own);
        ok(PROVIDERS, JsonValue.obj("id", prov.str("id"), "name", "MemG", "style", "gemini", "url", "http://127.0.0.1:" + PORT + "/v1beta", "memory", memory, "models", JsonValue.arr(m1, JsonValue.obj("id", "fake-gem2"))));
    }

    /** A model's own memory mode wins over its provider's; a model with none follows the provider. */
    private static void overrides(JsonValue prov, String g1) {
        check(Support.status("POST", PROVIDERS, JsonValue.obj("id", prov.str("id"), "name", "MemG", "style", "gemini", "url", "http://127.0.0.1:" + PORT + "/v1beta", "models", JsonValue.arr(JsonValue.obj("id", "fake-gem", "memory", "server")))) == 400, "a model's mode is checked too");
        jobs(g1);
        withModels(prov, "none", "explicit");   // the model asks for a saved copy, its provider doesn't
        AutopilotChats.local(AutopilotChats.say("One."));
        JsonValue c = AutopilotChats.chat("override on");
        eq(creates().size(), 1, "the model's own mode is used");
        check(gen().get(0).has("cachedContent"), gen().get(0).keys());
        Api.delete(AutopilotChats.CHATS + "/" + c.str("id"));
        withModels(prov, "explicit", "none");   // the provider offers it, this model says no
        AutopilotChats.local(AutopilotChats.say("Two."));
        c = AutopilotChats.chat("override off");
        check(creates().isEmpty() && !gen().get(0).has("cachedContent") && gen().get(0).has("systemInstruction"), "the model's own mode wins over the provider's");
        Api.delete(AutopilotChats.CHATS + "/" + c.str("id"));
        withModels(prov, "explicit", null);     // no override: the provider's
        AutopilotChats.local(AutopilotChats.say("Three."));
        c = AutopilotChats.chat("follows provider");
        eq(creates().size(), 1, "a model without its own mode follows its provider's");
        Api.delete(AutopilotChats.CHATS + "/" + c.str("id"));
    }

    /** A fallback: the next model gets the full prompt (shortened) and says so, memory is its own, the chat stays on it for the cooldown. */
    private static void switching(JsonValue prov, String g1, String g2) {
        save(prov, "explicit");
        jobs(g1, g2);
        AutopilotChats.local(search("a"), search("b"), search("c"), search("d"), search("e"), AutopilotChats.say(""), search("f"), AutopilotChats.say("Done."));
        JsonValue c = AutopilotChats.chat("A long job with many steps");
        String cid = c.str("id");
        List<JsonValue> g = raw().stream().filter(x -> x.str("path").contains(":generateContent")).toList();
        eq(g.size(), 8, c.get("log"));
        List<String> models = g.stream().map(AutopilotMemoryTests::model).toList();
        eq(models, List.of("fake-gem", "fake-gem", "fake-gem", "fake-gem", "fake-gem", "fake-gem", "fake-gem2", "fake-gem2"), "after the fallback the chat stays on the model that answered");
        List<JsonValue> made = creates();
        eq(made.stream().map(m -> m.get("body").str("model")).toList(), List.of("models/fake-gem", "models/fake-gem2"), "a saved copy for each model");
        String h1 = g.get(0).get("body").str("cachedContent"), h2 = g.get(6).get("body").str("cachedContent");
        check(!h1.equals(h2) && g.get(7).get("body").str("cachedContent").equals(h2), "memory belongs to the model that made it: " + h1 + " " + h2);
        check(g.get(6).get("body").get("contents").size() < g.get(5).get("body").get("contents").size() && history(g.get(6).get("body")).get(0).contains("Earlier steps") && history(g.get(6).get("body")).get(0).contains("A long job"), "the new model got the summary and the last steps");
        JsonValue note = c.get("log").find(x -> x.str("kind").equals("switch"));
        check(note.str("text").contains("empty answer") && note.str("text").matches(".*full prompt resent \\(about [0-9,]+ tokens\\).*"), note);
        // the cooldown (5 s here) over: the first model is tried again, and its copy (still live) is used, so only the new part goes
        Api.sleep(5.5);
        AutopilotChats.local(AutopilotChats.say("Back."));
        c = AutopilotChats.message(cid, "go on");
        List<JsonValue> back = raw();
        check(back.size() == 1 && model(back.get(0)).equals("fake-gem") && back.get(0).get("body").str("cachedContent").equals(h1), back.size() + " " + (back.isEmpty() ? "" : back.get(0).str("path")));
        JsonValue note2 = c.get("log").filter(x -> x.str("kind").equals("switch")).get(1);
        check(note2.str("text").contains("saved copy") && !note2.str("text").contains("full prompt resent"), note2);
        Api.delete(AutopilotChats.CHATS + "/" + cid);
    }
}
