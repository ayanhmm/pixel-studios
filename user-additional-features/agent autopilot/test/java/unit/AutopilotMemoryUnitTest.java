package addontests.autopilot.unit;

import pixelstudios.addons.autopilot.llm.AutopilotLlm;
import pixelstudios.addons.autopilot.llm.AutopilotMemory;
import pixelstudios.addons.autopilot.validation.ProviderValidator;
import pixelstudios.util.Util;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Model memory (2026-12-16): the chat's records (made, reused, expired, one per model and job), the model to stay on, the shortened history. */
final class AutopilotMemoryUnitTest {
    private AutopilotMemoryUnitTest() {}

    private static Map<String, Object> msg(String role, String text) { return Util.obj("role", role, "text", text); }

    static void run() {
        records();
        sticky();
        compacting();
        modes();
    }

    private static void records() {
        Map<String, Object> mem = new LinkedHashMap<>();
        AutopilotLlm.Ask ask = new AutopilotLlm.Ask("rules", List.of(), List.of(Util.obj("name", "t1")), 100);
        String fp = AutopilotMemory.fingerprint("m1", ask);
        check(AutopilotMemory.live(mem, "p/m1", "talking", fp) == null, "no record yet");
        AutopilotMemory.remember(mem, "p/m1", "talking", "cachedContents/a", Util.now() + 600, fp);
        check(AutopilotMemory.live(mem, "p/m1", "talking", fp) != null, "a live record is reused");
        check(AutopilotMemory.live(mem, "p/m2", "talking", fp) == null, "memory belongs to the model that made it");
        check(AutopilotMemory.live(mem, "p/m1", "writing", fp) == null, "and to the job (a different fixed block)");
        check(AutopilotMemory.live(mem, "p/m1", "talking", AutopilotMemory.fingerprint("m1", new AutopilotLlm.Ask("rules changed", List.of(), List.of(Util.obj("name", "t1")), 100))) == null, "changed instructions: out of date");
        check(!fp.equals(AutopilotMemory.fingerprint("m1", new AutopilotLlm.Ask("rules", List.of(), List.of(Util.obj("name", "t1"), Util.obj("name", "t2")), 100))), "changed tools: out of date");
        AutopilotMemory.remember(mem, "p/m1", "talking", "cachedContents/a", Util.now() + 10, fp);
        check(AutopilotMemory.live(mem, "p/m1", "talking", fp) == null, "one about to expire (30 s) isn't used");
        AutopilotMemory.remember(mem, "p/m1", "talking", "cachedContents/a", Util.now() - 5, fp);
        check(AutopilotMemory.live(mem, "p/m1", "talking", fp) == null, "an expired one isn't used");
        AutopilotMemory.remember(mem, "p/m1", "talking", "cachedContents/b", Util.now() + 600, fp);
        AutopilotMemory.drop(mem, "p/m1", "talking");
        check(AutopilotMemory.live(mem, "p/m1", "talking", fp) == null, "a dropped (dead) record is gone");
        AutopilotMemory.deny(mem, "p/m1", "talking", 600);
        check(AutopilotMemory.denied(mem, "p/m1", "talking") && AutopilotMemory.live(mem, "p/m1", "talking", fp) == null, "a refused copy isn't asked for again for a while");
        AutopilotMemory.deny(mem, "p/m1", "talking", 0);
        check(!AutopilotMemory.denied(mem, "p/m1", "talking"));
    }

    private static void sticky() {
        Map<String, Object> mem = new LinkedHashMap<>();
        eq(AutopilotMemory.sticky(mem, "talking"), "", "nothing to stay on at first");
        AutopilotMemory.stay(mem, "talking", "p/second", 300);
        eq(AutopilotMemory.sticky(mem, "talking"), "p/second");
        eq(AutopilotMemory.sticky(mem, "writing"), "", "per job");
        Object hold = ((Map<?, ?>) ((Map<?, ?>) mem.get("sticky")).get("talking")).get("retry_at");
        AutopilotMemory.stay(mem, "talking", "p/second", 300);
        eq(((Map<?, ?>) ((Map<?, ?>) mem.get("sticky")).get("talking")).get("retry_at"), hold, "each answer doesn't push the end back");
        AutopilotMemory.release(mem, "talking");
        eq(AutopilotMemory.sticky(mem, "talking"), "", "the first model answered again: released");
        AutopilotMemory.stay(mem, "talking", "p/second", 0);
        eq(AutopilotMemory.sticky(mem, "talking"), "", "a cooldown that is over: the first model is tried again");
    }

    private static void compacting() {
        List<Map<String, Object>> msgs = new ArrayList<>(List.of(msg("user", "Make a sunrise video, long brief " + "x".repeat(500))));
        for (int i = 0; i < 6; i++) {
            msgs.add(Util.obj("role", "assistant", "text", "", "calls", List.of(Util.obj("id", "c" + i, "name", "search_catalog", "args", Util.obj("query", "q" + i)))));
            msgs.add(Util.obj("role", "tool", "text", "result " + i, "call_id", "c" + i));
        }
        msgs.add(msg("user", "(Context from the studio ...)"));
        List<Map<String, Object>> few = AutopilotMemory.compact(msgs.subList(0, 4), 6);
        eq(few.size(), 4, "a short chat is sent as it is");
        List<Map<String, Object>> out = AutopilotMemory.compact(msgs, 6);
        check(out.size() < msgs.size() && out.size() >= 6, out.size());
        check(Util.str(out.get(0), "role").equals("user") && Util.str(out.get(0), "text").contains("Earlier steps") && Util.str(out.get(0), "text").contains("Make a sunrise video"), "the owner's request is kept in the digest: " + out.get(0));
        check(Util.str(out.get(1), "role").equals("assistant"), "kept steps start with a call");
        eq(out.get(out.size() - 1), msgs.get(msgs.size() - 1), "the newest message is untouched");
        for (int i = 1; i < out.size(); i++)
            if (Util.str(out.get(i), "role").equals("tool")) check(Util.str(out.get(i - 1), "role").equals("assistant") || Util.str(out.get(i - 1), "role").equals("tool"), "a result stays after its call");
        check(AutopilotMemory.estimate(new AutopilotLlm.Ask("s", out, List.of(), 1)) < AutopilotMemory.estimate(new AutopilotLlm.Ask("s", msgs, List.of(), 1)) || msgs.size() < 8, "smaller");
    }

    private static void modes() {
        eq(AutopilotMemory.mode(Util.obj("style", "gemini")), "none", "default: send everything");
        eq(AutopilotMemory.mode(Util.obj("style", "gemini", "memory", "explicit")), "explicit");
        eq(AutopilotMemory.mode(Util.obj("style", "openai", "memory", "explicit")), "none", "a saved copy only for gemini");
        eq(AutopilotMemory.mode(Util.obj("style", "openai", "memory", "prefix")), "prefix");
        eq(AutopilotMemory.mode(Util.obj("style", "openai", "memory", "server")), "none", "server memory is not built");
        Map<String, Object> pg = Util.obj("style", "gemini", "memory", "prefix");
        eq(AutopilotMemory.mode(pg, Util.obj("id", "m")), "prefix", "a model with no mode of its own follows its provider");
        eq(AutopilotMemory.mode(pg, Util.obj("id", "m", "memory", "explicit")), "explicit", "its own mode wins");
        eq(AutopilotMemory.mode(pg, Util.obj("id", "m", "memory", "none")), "none");
        eq(AutopilotMemory.mode(Util.obj("style", "openai", "memory", "prefix"), Util.obj("memory", "explicit")), "none", "a saved copy only for gemini, even as a model's own");
        eq(AutopilotMemory.mode(pg, Util.obj("memory", "")), "prefix");
        Map<String, Object> g = Util.obj("name", "G", "style", "gemini", "url", "https://x.test/v1beta");
        eq(ProviderValidator.fields(g).memory(), "none", "a provider's memory mode starts as none");
        eq(ProviderValidator.fields(Util.obj("name", "G", "style", "gemini", "url", "https://x.test/v1beta", "memory", "explicit")).memory(), "explicit");
        for (Map<String, Object> bad : List.of(Util.obj("name", "G", "style", "gemini", "url", "https://x.test/v1beta", "memory", "server"), Util.obj("name", "G", "style", "openai", "url", "https://x.test/v1", "memory", "explicit")))
            try { ProviderValidator.fields(bad); check(false, "refused: " + bad); } catch (IllegalArgumentException expected) { check(expected.getMessage().length() > 10); }
        AutopilotMemory.Values v = AutopilotMemory.config();
        check(v.shortAnswerSeconds() == 90 && v.answerSeconds() == 180 && v.longAnswerSeconds() == 300, "a look at a picture may not hold a run as long as a whole document");
        check(v.cooldownSeconds() >= 0 && v.keepMessages() > 0 && v.ttlSeconds() > 0, v);
    }
}
