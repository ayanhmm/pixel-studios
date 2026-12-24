package addontests.autopilot;

import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;

import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Part of the autopilot group: approval cards, money caps, rate limits, pinned chats, removing a provider. */
final class AutopilotLimits {
    private AutopilotLimits() {}

    private static final String PROVIDERS = "/api/autopilot/providers";

    private static JsonValue build(String video) { return AutopilotChats.use("build_video", JsonValue.obj("video_id", video)); }

    private static JsonValue caps(double chatMoney) { return JsonValue.obj("chat_tokens", 0, "day_tokens", 0, "chat_money", chatMoney, "day_money", 0); }

    private static String lastMessage() { return AutopilotChats.body(-1).get("messages").get(-1).toString(); }

    static void cardsAndLimits(String cid, JsonValue loc2, AutopilotTests.Providers p) {
        stopWhenIdle(cid);
        approvalCards(cid);
        JsonValue far2 = moneyCap(loc2, p.gem());
        shortWait(loc2, far2);
        notEnabled(loc2, far2, p.gem());
        pinned(cid, loc2, far2);
        payOnce();
        // 6. rename, delete; a provider removed takes its key with it
        ok(AutopilotChats.CHATS + "/" + cid + "/rename", JsonValue.obj("title", "Sunrise"));
        check(Api.get("/api/autopilot").get("chats").byId(cid).str("title").equals("Sunrise"));
        Api.delete(AutopilotChats.CHATS + "/" + cid);
        check(Support.status(AutopilotChats.CHATS + "/" + cid) == 404);
        Api.delete(PROVIDERS + "/" + p.paid().str("id"));
        check(!Text.read(p.keys()).contains("SECRET"));
        for (JsonValue x : List.of(p.loc(), p.gem())) Api.delete(PROVIDERS + "/" + x.str("id"));
    }

    /** (review 2026-12-11 #5) Stop on a chat that isn't working marks nothing: its next message is answered, not stopped at once. */
    private static void stopWhenIdle(String cid) {
        AutopilotChats.local(AutopilotChats.say("First answer."));
        JsonValue c = AutopilotChats.message(cid, "hello");
        ok(AutopilotChats.CHATS + "/" + cid + "/stop", JsonValue.obj());
        AutopilotChats.local(AutopilotChats.say("Second answer."));
        c = AutopilotChats.message(cid, "and again");
        check(c.str("state").equals("done") && Support.last(c.get("log").filter(x -> x.opt("kind").is("assistant"))).str("text").equals("Second answer."), c.str("state"), c.str("status"));
    }

    /** An Ask me card: run with the owner's values; then a deny with a reason. */
    private static void approvalCards(String cid) {
        String answer = AutopilotChats.CHATS + "/" + cid + "/answer";
        AutopilotChats.local(build("rl-aaaaaa"), AutopilotChats.say("ok"));
        JsonValue c = AutopilotChats.message(cid, "build");
        JsonValue a = AutopilotChats.open(c).get(0);
        check(a.get("args").is(JsonValue.obj("video_id", "rl-aaaaaa")), a);
        String id = a.str("id");
        check(Support.status("POST", answer, JsonValue.obj("approval", id, "how", "once", "args", "nope")) == 400, "changed values must be an object");
        ok(answer, JsonValue.obj("approval", id, "how", "once", "args", JsonValue.obj("video_id", "rl-bbbbbb")));
        c = AutopilotChats.await(cid);
        a = c.get("approvals").byId(id);
        String told = lastMessage();
        check(a.truthy("edited") && a.get("args").is(JsonValue.obj("video_id", "rl-bbbbbb")) && told.contains("changed your input") && told.contains("rl-bbbbbb"), a, told);
        AutopilotChats.local(build("rl-aaaaaa"), AutopilotChats.say("ok"));
        c = AutopilotChats.message(cid, "build again");
        ok(answer, JsonValue.obj("approval", AutopilotChats.open(c).get(0).str("id"), "how", "deny", "reason", "Not today, REASON-MARK"));
        c = AutopilotChats.await(cid);
        check(lastMessage().contains("REASON-MARK") && (c.get("log").get(-2).str("text") + c.get("log").get(-3).str("text")).contains("REASON-MARK"), Support.tail(c.get("log").list(), 3));
    }

    /** A money cap: the paid model is left out, a free one goes on; then the paid card says what an answer may cost. */
    private static JsonValue moneyCap(JsonValue loc2, JsonValue gem) {
        JsonValue far2 = ok(PROVIDERS, JsonValue.obj("name", "Far2", "style", "anthropic", "url", "http://127.0.0.1:" + TestEnvironment.AP_REMOTE + "/v1", "plan", "paid",
                "models", JsonValue.arr(JsonValue.obj("id", "fake-p", "price_in", 3, "price_out", 15)))).get("provider");
        ok(PROVIDERS + "/" + far2.str("id") + "/key", JsonValue.obj("key", "sk-test-OTHER-456"));
        String paid = far2.str("id") + "/fake-p";
        ok(AutopilotChats.SETTINGS, JsonValue.obj("paid", "allowed", "caps", caps(0.0001), "jobs", JsonValue.obj("talking", JsonValue.arr(paid, gem.str("id") + "/fake-gem"))));
        AutopilotChats.remote(AutopilotChats.say("paid answer"), AutopilotChats.say("should not be asked"));
        AutopilotChats.local(AutopilotChats.say("free answer"));
        JsonValue c = AutopilotChats.chat("one");
        check(AutopilotChats.lastEntry(c).str("text").equals("paid answer") && c.get("usage").dbl("cost") > 0.0001, c.get("usage"));
        c = AutopilotChats.message(c.str("id"), "two");
        check(AutopilotChats.lastEntry(c).str("text").equals("free answer") && AutopilotChats.remoteLog().size() == 1
                && c.get("log").any(x -> AutopilotChats.text(x).contains("spending cap") && AutopilotChats.text(x).contains("free models")), Support.tail(c.get("log").list(), 3));
        // the paid card says what an answer may cost
        ok(AutopilotChats.SETTINGS, JsonValue.obj("paid", "ask", "caps", caps(0), "jobs", JsonValue.obj("talking", JsonValue.arr(loc2.str("id") + "/fake-big", paid))));
        AutopilotChats.local(AutopilotChats.limited("1"));
        c = AutopilotChats.chat("three");
        JsonValue card = AutopilotChats.open(c).get(0);
        check(card.str("kind").equals("paid") && card.str("cost").startsWith("This answer: about $") && card.str("cost").contains("longest reply"), card);
        ok(AutopilotChats.CHATS + "/" + c.str("id") + "/answer", JsonValue.obj("approval", card.str("id"), "how", "deny"));
        AutopilotChats.await(c.str("id"));
        return far2;
    }

    /** (2026-12-24) No model can look: the first look waits once, the next one says so at once, and the chat goes on without them. */
    private static void looksWaitOnce(String talks) {
        JsonValue seer = ok(PROVIDERS, JsonValue.obj("name", "Seer", "style", "openai", "url", "http://127.0.0.1:" + TestEnvironment.AP_REMOTE + "/v1", "plan", "free",
                "models", JsonValue.arr(JsonValue.obj("id", "fake-eyes", "vision", true)))).get("provider");
        ok(PROVIDERS + "/" + seer.str("id") + "/key", JsonValue.obj("key", "sk-test-SEER-789"));
        String looks = seer.str("id") + "/fake-eyes";
        ok(AutopilotChats.SETTINGS, JsonValue.obj("jobs", JsonValue.obj("talking", JsonValue.arr(talks), "pictures", JsonValue.arr(looks))));
        String pic = AutopilotChats.state().get("images").find(i -> i.str("file").endsWith(".svg") || i.str("file").endsWith(".png")).str("id");
        JsonValue down = JsonValue.obj("status", 502), look = AutopilotChats.use("look_at_picture", JsonValue.obj("image_id", pic, "question", "ok?"));
        AutopilotChats.remote(down, down, down, down, down, down);
        AutopilotChats.local(look, look, AutopilotChats.say("Went on."));
        JsonValue c = AutopilotChats.chat("look twice");
        eq(c.get("log").filter(x -> AutopilotChats.text(x).contains("busy for a moment")).size(), 1, c.get("log"));
        List<JsonValue> st = c.get("log").filter(x -> x.opt("kind").is("step"));
        check(st.size() == 2 && st.stream().allMatch(x -> !x.truthy("ok") && x.str("detail").contains("no model could look just now")), st);
        eq(AutopilotChats.lastEntry(c).str("text"), "Went on.", c.get("log"));
        AutopilotChats.remote();
        Api.delete(PROVIDERS + "/" + seer.str("id"));
    }

    /**
     * (2026-12-09, found testing on FreeLLMAPI) every model only briefly limited ("free again in 1 s"): it waits that long
     * and asks again instead of failing the chat; the rest is what the provider said, not two minutes.
     */
    private static void shortWait(JsonValue loc2, JsonValue far2) {
        String big = loc2.str("id") + "/fake-big";
        ok(AutopilotChats.SETTINGS, JsonValue.obj("jobs", JsonValue.obj("talking", JsonValue.arr(big))));
        AutopilotChats.local(AutopilotChats.limited("1"), AutopilotChats.say("After a short wait."));
        JsonValue c = AutopilotChats.chat("four");
        check(AutopilotChats.lastEntry(c).str("text").equals("After a short wait.") && c.get("log").any(x -> AutopilotChats.text(x).contains("busy for a moment")), Support.tail(c.get("log").list(), 4));
        // (2026-12-24, found in the owner's workflow run) the only model's provider fails once on its own side: it is asked again after its rest
        AutopilotChats.local(JsonValue.obj("status", 502), AutopilotChats.say("Back after the 502."));
        c = AutopilotChats.chat("four again");
        check(AutopilotChats.lastEntry(c).str("text").equals("Back after the 502."), Support.tail(c.get("log").list(), 4));
        // but not for ever
        AutopilotChats.local(JsonValue.obj("status", 502), JsonValue.obj("status", 502), JsonValue.obj("status", 502), AutopilotChats.say("too late"));
        c = AutopilotChats.chat("four more");
        check(c.str("state").equals("failed") && c.str("status").contains("No model could answer"), c.str("state"), c.str("status"));
        AutopilotChats.local(AutopilotChats.say("Rested."));   // its rest is over before the next check
        check(AutopilotChats.lastEntry(AutopilotChats.chat("four last")).str("text").equals("Rested."), "asked again after its rest");
        looksWaitOnce(big);
        ok(AutopilotChats.SETTINGS, JsonValue.obj("jobs", JsonValue.obj("talking", JsonValue.arr(big, far2.str("id") + "/fake-p"))));
        ok(AutopilotChats.SETTINGS, JsonValue.obj("rules", "", "prompts", JsonValue.arr()));
        check(Api.get("/api/autopilot").str("rules").equals(""));
    }

    /**
     * (2026-12-20, found in a real workflow run) a model that says this kind of chat "is not enabled" rests instead of being
     * asked every turn, and the switch note names its reason, not the one of a model skipped on the way (here: paid, switched off).
     */
    private static void notEnabled(JsonValue loc2, JsonValue far2, JsonValue gem) {
        String big = loc2.str("id") + "/fake-big";
        ok(AutopilotChats.SETTINGS, JsonValue.obj("paid", "never", "jobs", JsonValue.obj("talking", JsonValue.arr(big, far2.str("id") + "/fake-p", gem.str("id") + "/fake-gem"))));
        AutopilotChats.local(JsonValue.obj("status", 400, "body", JsonValue.obj("error", JsonValue.obj("message", "Multiturn chat is not enabled for this model"))), AutopilotChats.say("Gem answered."));
        JsonValue c = AutopilotChats.chat("seven");
        String note = c.get("log").filter(x -> x.opt("kind").is("switch")).stream().map(AutopilotChats::text).filter(t -> t.startsWith("Switched from")).findFirst().orElse("");
        check(AutopilotChats.lastEntry(c).str("text").equals("Gem answered.") && note.contains("not enabled") && !note.contains("switched off"), note, Support.tail(c.get("log").list(), 4));
        AutopilotChats.local(AutopilotChats.say("Gem again."));   // (a new script starts the log again)
        c = AutopilotChats.chat("eight");   // a new chat: nothing keeps it on Gem but the rest
        List<JsonValue> since = AutopilotChats.localLog();   // (Gem may also make its saved copy)
        check(AutopilotChats.lastEntry(c).str("text").equals("Gem again.") && since.stream().noneMatch(x -> x.str("path").endsWith("/chat/completions")),
                "the model that isn't enabled for chats rests", since.stream().map(x -> x.str("path")).toList(), Support.tail(c.get("log").list(), 4));
        ok(AutopilotChats.SETTINGS, JsonValue.obj("paid", "ask", "jobs", JsonValue.obj("talking", JsonValue.arr(big, far2.str("id") + "/fake-p"))));
    }

    /**
     * (owner's review 2026-12-11) "Allow once" pays for one paid call: the paid model it was for fails, and the next paid
     * model in the same turn asks again instead of running on the same yes.
     */
    private static void payOnce() {
        JsonValue far3 = ok(PROVIDERS, JsonValue.obj("name", "Far3", "style", "anthropic", "url", "http://127.0.0.1:" + TestEnvironment.AP_REMOTE + "/v1", "plan", "paid",
                "models", JsonValue.arr(JsonValue.obj("id", "fake-p", "price_in", 3, "price_out", 15), JsonValue.obj("id", "fake-q", "price_in", 3, "price_out", 15)))).get("provider");
        ok(PROVIDERS + "/" + far3.str("id") + "/key", JsonValue.obj("key", "sk-test-THIRD-789"));
        ok(AutopilotChats.SETTINGS, JsonValue.obj("paid", "ask", "caps", caps(0), "jobs", JsonValue.obj("talking", JsonValue.arr(far3.str("id") + "/fake-p", far3.str("id") + "/fake-q"))));
        AutopilotChats.remote(JsonValue.obj("status", 500), AutopilotChats.say("ran on the same yes"));
        JsonValue c = AutopilotChats.chat("six");
        String cid = c.str("id"), first = AutopilotChats.open(c).get(0).str("id");
        ok(AutopilotChats.CHATS + "/" + cid + "/answer", JsonValue.obj("approval", first, "how", "once"));
        c = AutopilotChats.await(cid);
        List<JsonValue> open = AutopilotChats.open(c);
        check(AutopilotChats.remoteLog().size() == 1 && open.size() == 1 && open.get(0).str("kind").equals("paid") && !open.get(0).str("id").equals(first)
                && !c.truthy("paid_once"), AutopilotChats.remoteLog().size(), open, Support.tail(c.get("log").list(), 4));
        ok(AutopilotChats.CHATS + "/" + cid + "/answer", JsonValue.obj("approval", open.get(0).str("id"), "how", "deny"));
        AutopilotChats.await(cid);
        Api.delete(PROVIDERS + "/" + far3.str("id"));
    }

    /** (2026-12-09) pinned chats can't be deleted; a search looks in names and in what was said. */
    private static void pinned(String cid, JsonValue loc2, JsonValue far2) {
        ok(AutopilotChats.CHATS + "/" + cid + "/pin", JsonValue.obj("pinned", true));
        check(Api.get(AutopilotChats.CHATS).get("chats").byId(cid).truthy("pinned") && Api.get(AutopilotChats.CHATS + "/" + cid).truthy("pinned"));
        int st = Support.status("DELETE", AutopilotChats.CHATS + "/" + cid, null);
        check(st == 400 || st == 409, "a pinned chat can't be deleted");
        ok(AutopilotChats.CHATS + "/" + cid + "/pin", JsonValue.obj("pinned", false));
        JsonValue found = Api.get(AutopilotChats.CHATS + "?q=" + Text.quote("WORKED fallback")).get("chats");
        check(found.strs("id").equals(List.of(cid)) && found.get(0).str("hit").contains("Fallback worked"), found);
        check(Api.get(AutopilotChats.CHATS + "?q=zzz-nothing-here").get("chats").is(JsonValue.arr()));
        for (JsonValue p : List.of(loc2, far2)) Api.delete(PROVIDERS + "/" + p.str("id"));
    }
}
