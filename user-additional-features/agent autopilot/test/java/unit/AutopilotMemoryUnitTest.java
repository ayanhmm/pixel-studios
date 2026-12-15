package addontests.autopilot.unit;

import pixelstudios.addons.autopilot.llm.ApLlm;
import pixelstudios.addons.autopilot.llm.ApMemory;
import pixelstudios.addons.autopilot.validation.ProviderValidator;
import pixelstudios.util.U;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Model memory (2026-12-16): the chat's records (made, reused, expired, one per model and job), the model to stay on, the shortened history. */
final class AutopilotMemoryUnitTest {
    private AutopilotMemoryUnitTest() {}

    private static Map<String, Object> msg(String role, String text) { return U.obj("role", role, "text", text); }

    static void run() {
        records();
        sticky();
        compacting();
        modes();
    }

    private static void records() {
        Map<String, Object> mem = new LinkedHashMap<>();
        ApLlm.Ask ask = new ApLlm.Ask("rules", List.of(), List.of(U.obj("name", "t1")), 100);
        String fp = ApMemory.fingerprint("m1", ask);
        check(ApMemory.live(mem, "p/m1", "talking", fp) == null, "no record yet");
        ApMemory.remember(mem, "p/m1", "talking", "cachedContents/a", U.now() + 600, fp);
        check(ApMemory.live(mem, "p/m1", "talking", fp) != null, "a live record is reused");
        check(ApMemory.live(mem, "p/m2", "talking", fp) == null, "memory belongs to the model that made it");
        check(ApMemory.live(mem, "p/m1", "writing", fp) == null, "and to the job (a different fixed block)");
        check(ApMemory.live(mem, "p/m1", "talking", ApMemory.fingerprint("m1", new ApLlm.Ask("rules changed", List.of(), List.of(U.obj("name", "t1")), 100))) == null, "changed instructions: out of date");
        check(!fp.equals(ApMemory.fingerprint("m1", new ApLlm.Ask("rules", List.of(), List.of(U.obj("name", "t1"), U.obj("name", "t2")), 100))), "changed tools: out of date");
        ApMemory.remember(mem, "p/m1", "talking", "cachedContents/a", U.now() + 10, fp);
        check(ApMemory.live(mem, "p/m1", "talking", fp) == null, "one about to expire (30 s) isn't used");
        ApMemory.remember(mem, "p/m1", "talking", "cachedContents/a", U.now() - 5, fp);
        check(ApMemory.live(mem, "p/m1", "talking", fp) == null, "an expired one isn't used");
        ApMemory.remember(mem, "p/m1", "talking", "cachedContents/b", U.now() + 600, fp);
        ApMemory.drop(mem, "p/m1", "talking");
        check(ApMemory.live(mem, "p/m1", "talking", fp) == null, "a dropped (dead) record is gone");
        ApMemory.deny(mem, "p/m1", "talking", 600);
        check(ApMemory.denied(mem, "p/m1", "talking") && ApMemory.live(mem, "p/m1", "talking", fp) == null, "a refused copy isn't asked for again for a while");
        ApMemory.deny(mem, "p/m1", "talking", 0);
        check(!ApMemory.denied(mem, "p/m1", "talking"));
    }

    private static void sticky() {
        Map<String, Object> mem = new LinkedHashMap<>();
        eq(ApMemory.sticky(mem, "talking"), "", "nothing to stay on at first");
        ApMemory.stay(mem, "talking", "p/second", 300);
        eq(ApMemory.sticky(mem, "talking"), "p/second");
        eq(ApMemory.sticky(mem, "writing"), "", "per job");
        Object hold = ((Map<?, ?>) ((Map<?, ?>) mem.get("sticky")).get("talking")).get("retry_at");
        ApMemory.stay(mem, "talking", "p/second", 300);
        eq(((Map<?, ?>) ((Map<?, ?>) mem.get("sticky")).get("talking")).get("retry_at"), hold, "each answer doesn't push the end back");
        ApMemory.release(mem, "talking");
        eq(ApMemory.sticky(mem, "talking"), "", "the first model answered again: released");
        ApMemory.stay(mem, "talking", "p/second", 0);
        eq(ApMemory.sticky(mem, "talking"), "", "a cooldown that is over: the first model is tried again");
    }

    private static void compacting() {
        List<Map<String, Object>> msgs = new ArrayList<>(List.of(msg("user", "Make a sunrise video, long brief " + "x".repeat(500))));
        for (int i = 0; i < 6; i++) {
            msgs.add(U.obj("role", "assistant", "text", "", "calls", List.of(U.obj("id", "c" + i, "name", "search_catalog", "args", U.obj("query", "q" + i)))));
            msgs.add(U.obj("role", "tool", "text", "result " + i, "call_id", "c" + i));
        }
        msgs.add(msg("user", "(Context from the studio ...)"));
        List<Map<String, Object>> few = ApMemory.compact(msgs.subList(0, 4), 6);
        eq(few.size(), 4, "a short chat is sent as it is");
        List<Map<String, Object>> out = ApMemory.compact(msgs, 6);
        check(out.size() < msgs.size() && out.size() >= 6, out.size());
        check(U.str(out.get(0), "role").equals("user") && U.str(out.get(0), "text").contains("Earlier steps") && U.str(out.get(0), "text").contains("Make a sunrise video"), "the owner's request is kept in the digest: " + out.get(0));
        check(U.str(out.get(1), "role").equals("assistant"), "kept steps start with a call");
        eq(out.get(out.size() - 1), msgs.get(msgs.size() - 1), "the newest message is untouched");
        for (int i = 1; i < out.size(); i++)
            if (U.str(out.get(i), "role").equals("tool")) check(U.str(out.get(i - 1), "role").equals("assistant") || U.str(out.get(i - 1), "role").equals("tool"), "a result stays after its call");
        check(ApMemory.estimate(new ApLlm.Ask("s", out, List.of(), 1)) < ApMemory.estimate(new ApLlm.Ask("s", msgs, List.of(), 1)) || msgs.size() < 8, "smaller");
    }

    private static void modes() {
        eq(ApMemory.mode(U.obj("style", "gemini")), "none", "default: send everything");
        eq(ApMemory.mode(U.obj("style", "gemini", "memory", "explicit")), "explicit");
        eq(ApMemory.mode(U.obj("style", "openai", "memory", "explicit")), "none", "a saved copy only for gemini");
        eq(ApMemory.mode(U.obj("style", "openai", "memory", "prefix")), "prefix");
        eq(ApMemory.mode(U.obj("style", "openai", "memory", "server")), "none", "server memory is not built");
        Map<String, Object> pg = U.obj("style", "gemini", "memory", "prefix");
        eq(ApMemory.mode(pg, U.obj("id", "m")), "prefix", "a model with no mode of its own follows its provider");
        eq(ApMemory.mode(pg, U.obj("id", "m", "memory", "explicit")), "explicit", "its own mode wins");
        eq(ApMemory.mode(pg, U.obj("id", "m", "memory", "none")), "none");
        eq(ApMemory.mode(U.obj("style", "openai", "memory", "prefix"), U.obj("memory", "explicit")), "none", "a saved copy only for gemini, even as a model's own");
        eq(ApMemory.mode(pg, U.obj("memory", "")), "prefix");
        Map<String, Object> g = U.obj("name", "G", "style", "gemini", "url", "https://x.test/v1beta");
        eq(ProviderValidator.fields(g).memory(), "none", "a provider's memory mode starts as none");
        eq(ProviderValidator.fields(U.obj("name", "G", "style", "gemini", "url", "https://x.test/v1beta", "memory", "explicit")).memory(), "explicit");
        for (Map<String, Object> bad : List.of(U.obj("name", "G", "style", "gemini", "url", "https://x.test/v1beta", "memory", "server"), U.obj("name", "G", "style", "openai", "url", "https://x.test/v1", "memory", "explicit")))
            try { ProviderValidator.fields(bad); check(false, "refused: " + bad); } catch (IllegalArgumentException expected) { check(expected.getMessage().length() > 10); }
        ApMemory.Values v = ApMemory.config();
        check(v.cooldownSeconds() >= 0 && v.keepMessages() > 0 && v.ttlSeconds() > 0, v);
    }
}
