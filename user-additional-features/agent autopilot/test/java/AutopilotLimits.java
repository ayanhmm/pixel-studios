package addontests.autopilot;

import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.Env;
import testsupport.helpers.J;
import testsupport.helpers.Text;

import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;

/** Part of the autopilot group: approval cards, money caps, rate limits, pinned chats, removing a provider. */
final class AutopilotLimits {
    private AutopilotLimits() {}

    private static final String PROVIDERS = "/api/autopilot/providers";

    private static J build(String video) { return Ap.use("build_video", J.obj("video_id", video)); }

    private static J caps(double chatMoney) { return J.obj("chat_tokens", 0, "day_tokens", 0, "chat_money", chatMoney, "day_money", 0); }

    private static String lastMessage() { return Ap.body(-1).get("messages").get(-1).toString(); }

    static void cardsAndLimits(String cid, J loc2, AutopilotTests.Providers p) {
        stopWhenIdle(cid);
        approvalCards(cid);
        J far2 = moneyCap(loc2, p.gem());
        shortWait(loc2, far2);
        pinned(cid, loc2, far2);
        payOnce();
        // 6. rename, delete; a provider removed takes its key with it
        ok(Ap.CHATS + "/" + cid + "/rename", J.obj("title", "Sunrise"));
        check(Api.get("/api/autopilot").get("chats").byId(cid).str("title").equals("Sunrise"));
        Api.delete(Ap.CHATS + "/" + cid);
        check(Support.status(Ap.CHATS + "/" + cid) == 404);
        Api.delete(PROVIDERS + "/" + p.paid().str("id"));
        check(!Text.read(p.keys()).contains("SECRET"));
        for (J x : List.of(p.loc(), p.gem())) Api.delete(PROVIDERS + "/" + x.str("id"));
    }

    /** (review 2026-12-11 #5) Stop on a chat that isn't working marks nothing: its next message is answered, not stopped at once. */
    private static void stopWhenIdle(String cid) {
        Ap.local(Ap.say("First answer."));
        J c = Ap.message(cid, "hello");
        ok(Ap.CHATS + "/" + cid + "/stop", J.obj());
        Ap.local(Ap.say("Second answer."));
        c = Ap.message(cid, "and again");
        check(c.str("state").equals("done") && Support.last(c.get("log").filter(x -> x.opt("kind").is("assistant"))).str("text").equals("Second answer."), c.str("state"), c.str("status"));
    }

    /** An Ask me card: run with the owner's values; then a deny with a reason. */
    private static void approvalCards(String cid) {
        String answer = Ap.CHATS + "/" + cid + "/answer";
        Ap.local(build("rl-aaaaaa"), Ap.say("ok"));
        J c = Ap.message(cid, "build");
        J a = Ap.open(c).get(0);
        check(a.get("args").is(J.obj("video_id", "rl-aaaaaa")), a);
        String id = a.str("id");
        check(Support.status("POST", answer, J.obj("approval", id, "how", "once", "args", "nope")) == 400, "changed values must be an object");
        ok(answer, J.obj("approval", id, "how", "once", "args", J.obj("video_id", "rl-bbbbbb")));
        c = Ap.await(cid);
        a = c.get("approvals").byId(id);
        String told = lastMessage();
        check(a.truthy("edited") && a.get("args").is(J.obj("video_id", "rl-bbbbbb")) && told.contains("changed your input") && told.contains("rl-bbbbbb"), a, told);
        Ap.local(build("rl-aaaaaa"), Ap.say("ok"));
        c = Ap.message(cid, "build again");
        ok(answer, J.obj("approval", Ap.open(c).get(0).str("id"), "how", "deny", "reason", "Not today, REASON-MARK"));
        c = Ap.await(cid);
        check(lastMessage().contains("REASON-MARK") && (c.get("log").get(-2).str("text") + c.get("log").get(-3).str("text")).contains("REASON-MARK"), Support.tail(c.get("log").list(), 3));
    }

    /** A money cap: the paid model is left out, a free one goes on; then the paid card says what an answer may cost. */
    private static J moneyCap(J loc2, J gem) {
        J far2 = ok(PROVIDERS, J.obj("name", "Far2", "style", "anthropic", "url", "http://127.0.0.1:" + Env.AP_REMOTE + "/v1", "plan", "paid",
                "models", J.arr(J.obj("id", "fake-p", "price_in", 3, "price_out", 15)))).get("provider");
        ok(PROVIDERS + "/" + far2.str("id") + "/key", J.obj("key", "sk-test-OTHER-456"));
        String paid = far2.str("id") + "/fake-p";
        ok(Ap.SETTINGS, J.obj("paid", "allowed", "caps", caps(0.0001), "jobs", J.obj("talking", J.arr(paid, gem.str("id") + "/fake-gem"))));
        Ap.remote(Ap.say("paid answer"), Ap.say("should not be asked"));
        Ap.local(Ap.say("free answer"));
        J c = Ap.chat("one");
        check(Ap.lastEntry(c).str("text").equals("paid answer") && c.get("usage").dbl("cost") > 0.0001, c.get("usage"));
        c = Ap.message(c.str("id"), "two");
        check(Ap.lastEntry(c).str("text").equals("free answer") && Ap.remoteLog().size() == 1
                && c.get("log").any(x -> Ap.text(x).contains("spending cap") && Ap.text(x).contains("free models")), Support.tail(c.get("log").list(), 3));
        // the paid card says what an answer may cost
        ok(Ap.SETTINGS, J.obj("paid", "ask", "caps", caps(0), "jobs", J.obj("talking", J.arr(loc2.str("id") + "/fake-big", paid))));
        Ap.local(Ap.limited("1"));
        c = Ap.chat("three");
        J card = Ap.open(c).get(0);
        check(card.str("kind").equals("paid") && card.str("cost").startsWith("This answer: about $") && card.str("cost").contains("longest reply"), card);
        ok(Ap.CHATS + "/" + c.str("id") + "/answer", J.obj("approval", card.str("id"), "how", "deny"));
        Ap.await(c.str("id"));
        return far2;
    }

    /**
     * (2026-12-09, found testing on FreeLLMAPI) every model only briefly limited ("free again in 1 s"): it waits that long
     * and asks again instead of failing the chat; the rest is what the provider said, not two minutes.
     */
    private static void shortWait(J loc2, J far2) {
        String big = loc2.str("id") + "/fake-big";
        ok(Ap.SETTINGS, J.obj("jobs", J.obj("talking", J.arr(big))));
        Ap.local(Ap.limited("1"), Ap.say("After a short wait."));
        J c = Ap.chat("four");
        check(Ap.lastEntry(c).str("text").equals("After a short wait.") && c.get("log").any(x -> Ap.text(x).contains("busy for a moment")), Support.tail(c.get("log").list(), 4));
        ok(Ap.SETTINGS, J.obj("jobs", J.obj("talking", J.arr(big, far2.str("id") + "/fake-p"))));
        ok(Ap.SETTINGS, J.obj("rules", "", "prompts", J.arr()));
        check(Api.get("/api/autopilot").str("rules").equals(""));
    }

    /**
     * (owner's review 2026-12-11) "Allow once" pays for one paid call: the paid model it was for fails, and the next paid
     * model in the same turn asks again instead of running on the same yes.
     */
    private static void payOnce() {
        J far3 = ok(PROVIDERS, J.obj("name", "Far3", "style", "anthropic", "url", "http://127.0.0.1:" + Env.AP_REMOTE + "/v1", "plan", "paid",
                "models", J.arr(J.obj("id", "fake-p", "price_in", 3, "price_out", 15), J.obj("id", "fake-q", "price_in", 3, "price_out", 15)))).get("provider");
        ok(PROVIDERS + "/" + far3.str("id") + "/key", J.obj("key", "sk-test-THIRD-789"));
        ok(Ap.SETTINGS, J.obj("paid", "ask", "caps", caps(0), "jobs", J.obj("talking", J.arr(far3.str("id") + "/fake-p", far3.str("id") + "/fake-q"))));
        Ap.remote(J.obj("status", 500), Ap.say("ran on the same yes"));
        J c = Ap.chat("six");
        String cid = c.str("id"), first = Ap.open(c).get(0).str("id");
        ok(Ap.CHATS + "/" + cid + "/answer", J.obj("approval", first, "how", "once"));
        c = Ap.await(cid);
        List<J> open = Ap.open(c);
        check(Ap.remoteLog().size() == 1 && open.size() == 1 && open.get(0).str("kind").equals("paid") && !open.get(0).str("id").equals(first)
                && !c.truthy("paid_once"), Ap.remoteLog().size(), open, Support.tail(c.get("log").list(), 4));
        ok(Ap.CHATS + "/" + cid + "/answer", J.obj("approval", open.get(0).str("id"), "how", "deny"));
        Ap.await(cid);
        Api.delete(PROVIDERS + "/" + far3.str("id"));
    }

    /** (2026-12-09) pinned chats can't be deleted; a search looks in names and in what was said. */
    private static void pinned(String cid, J loc2, J far2) {
        ok(Ap.CHATS + "/" + cid + "/pin", J.obj("pinned", true));
        check(Api.get(Ap.CHATS).get("chats").byId(cid).truthy("pinned") && Api.get(Ap.CHATS + "/" + cid).truthy("pinned"));
        int st = Support.status("DELETE", Ap.CHATS + "/" + cid, null);
        check(st == 400 || st == 409, "a pinned chat can't be deleted");
        ok(Ap.CHATS + "/" + cid + "/pin", J.obj("pinned", false));
        J found = Api.get(Ap.CHATS + "?q=" + Text.quote("WORKED fallback")).get("chats");
        check(found.strs("id").equals(List.of(cid)) && found.get(0).str("hit").contains("Fallback worked"), found);
        check(Api.get(Ap.CHATS + "?q=zzz-nothing-here").get("chats").is(J.arr()));
        for (J p : List.of(loc2, far2)) Api.delete(PROVIDERS + "/" + p.str("id"));
    }
}
