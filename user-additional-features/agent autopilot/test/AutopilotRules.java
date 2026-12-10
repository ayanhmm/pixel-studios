package addontests.autopilot;

import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.J;

import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;

/** Part of the autopilot group: caps, rules, saved prompts, drafts that are written again, reviews. */
final class AutopilotRules {
    private AutopilotRules() {}

    /** What the next parts carry on with: the chat, the second local provider and a draft whose characters don't move. */
    record Made(String cid, J loc2, J still) {}

    private static J caps(Object chatTokens) { return J.obj("chat_tokens", chatTokens, "day_tokens", 0, "chat_money", 0, "day_money", 0); }

    private static J create(String draft, Object... more) {
        J a = J.obj("draft_id", draft, "project_id", "cinematic-nature");
        for (int i = 0; i < more.length; i += 2) a.put((String) more[i], more[i + 1]);
        return Ap.use("create_video", a);
    }

    private static boolean switched(J chat, String why) { return chat.get("log").any(x -> x.str("kind").equals("switch") && x.str("text").contains(why)); }

    static Made rulesAndReviews(J gem) {
        // 5. caps: a chat over its token cap stops
        ok(Ap.SETTINGS, J.obj("caps", caps(50)));
        Ap.local(Ap.say("one"), Ap.say("two"));
        J c = Ap.chat("first");
        c = Ap.message(c.str("id"), "second");
        List<J> end = Support.tail(c.get("log").list(), 2);
        check(List.of("stopped", "failed").contains(c.str("state")) && J.of(end).toString().toLowerCase().contains("cap"), end);
        ok(Ap.SETTINGS, J.obj("caps", caps(0)));

        // 5b. (2026-12-09) rules for every chat, saved prompts, a bad answer moving on, changed values and a reason on a
        // card, a money cap leaving paid models out, the paid card's cost
        ok(Ap.SETTINGS, J.obj("rules", "Videos are 30 seconds. RULE-MARK."));
        check(Api.get("/api/autopilot").str("rules").startsWith("Videos are 30 seconds"));
        for (J bad : List.of(J.arr(J.obj("name", "Bad Name", "text", "x")), J.arr(J.obj("name", "a", "text", "")), J.arr(J.obj("name", "a", "text", "x"), J.obj("name", "a", "text", "y"))))
            check(Support.status("POST", Ap.SETTINGS, J.obj("prompts", bad)) == 400, bad);
        check(ok(Ap.SETTINGS, J.obj("prompts", J.arr(J.obj("name", "Short", "text", "A video about {topic}.")))).get("settings").get("prompts")
                .is(J.arr(J.obj("name", "short", "text", "A video about {topic}."))));
        J loc2 = ok("/api/autopilot/providers", J.obj("name", "Here2", "style", "openai", "url", "http://127.0.0.1:" + testsupport.helpers.Env.AP_LOCAL + "/v1",
                "models", J.arr(J.obj("id", "fake-big")))).get("provider");
        J both = J.arr(loc2.str("id") + "/fake-big", gem.str("id") + "/fake-gem");
        ok(Ap.SETTINGS, J.obj("jobs", J.obj("talking", both, "writing", both)));
        Ap.local(Ap.say(""), Ap.say("Fallback worked."));
        c = Ap.chat("hi");
        String cid = c.str("id");
        check(Ap.body(0).toString().contains("RULE-MARK"), "the rules reach the model");
        check(Ap.lastEntry(c).str("text").equals("Fallback worked.") && switched(c, "empty answer"), Support.tail(c.get("log").list(), 3));
        // the writing model gives no JSON: the next one writes it
        Ap.local(AutopilotMaking.write("sea"), Ap.say("not a document"),
                Ap.say(J.obj("title", "Sea", "scenes", J.arr(J.obj("prompt", "waves"))).toString()), Ap.say("Drafted."));
        c = Ap.message(cid, "write one");
        check(c.get("drafts").size() == 1 && switched(c, "JSON document"), Support.tail(c.get("log").list(), 4));
        emojiIcon(cid);
        J still = stillDraft(cid);
        reviews(cid);
        return new Made(cid, loc2, still);
    }

    /**
     * (2026-12-09, the owner) a draft using an emoji-like "(bold)" icon is written again without it; a made-up voice model
     * ("lm-goonj") becomes the real voice model it names.
     */
    private static void emojiIcon(String cid) {
        J icon = ok("/api/images/code", J.obj("name", "AP scale (bold)", "svg", "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><circle cx=\"5\" cy=\"5\" r=\"4\"/></svg>", "tags", "thing, bold"));
        J state = Ap.state();
        List<J> vms = state.has("local_models") ? state.get("local_models").filter(m -> m.opt("role").is("voice")) : List.of();
        String model = "lm-" + (vms.isEmpty() ? "x" : vms.get(0).str("name").strip().split("\\s+")[0].toLowerCase());
        J withIcon = J.obj("title", "Scales", "voices", J.arr(J.obj("name", "N", "model", model, "default", true)),
                "scenes", J.arr(J.obj("prompt", "balance", "images", J.obj("things", J.arr("AP scale (bold)")))));
        Ap.local(AutopilotMaking.write("balance"), Ap.say(withIcon.toString()),
                Ap.say(withIcon.with("scenes", J.arr(J.obj("prompt", "balance, two hands weighing"))).toString()), Ap.say("Drafted."));
        J c = Ap.message(cid, "write the balance one");
        String w = Ap.lastOf(c, "write_video_document").str("detail");
        String sent = Ap.allSent();
        check(sent.contains("emoji-like icons the owner doesn't want: AP scale (bold)") && !w.contains("[icon]") && !w.contains("still uses emoji-like"), Support.head(w, 400));
        check(sent.contains("No emoji-like pictures") && sent.contains("icon = emoji-like"), "the writer is told, and the list marks them");
        if (!vms.isEmpty())
            check(w.contains("Voice models corrected to real ones") && w.contains(vms.get(0).str("id")), Support.head(w, 400));
        Api.delete("/api/images/" + icon.str("id"));
    }

    /** (2026-12-09) a draft whose characters don't move isn't made into a video unless the owner asked for it (as_is). */
    private static J stillDraft(String cid) {
        J still = J.obj("title", "Still", "images", J.arr(J.obj("name", "AP walker", "kind", "character", "notes", "a walker")),
                "scenes", J.arr(J.obj("prompt", "a walk", "images", J.obj("characters", J.arr("AP walker")))));
        Ap.local(AutopilotMaking.write("walk"), Ap.say(still.toString()), Ap.say(still.toString()), Ap.say("Drafted."));
        J c = Ap.message(cid, "write the walk");
        String w = Ap.lastOf(c, "write_video_document").str("detail");
        check(w.contains("don't move or act"), Support.head(w, 300));
        String dr = w.split("Draft ", -1)[1].split(":", -1)[0];
        Ap.local(create(dr), create(dr, "as_is", true), Ap.say("Made."));
        c = Ap.message(cid, "make it");
        List<J> ap = Ap.open(c);   // as_is is the owner's to give: it asks even though creating is allowed
        check(!ap.isEmpty() && ap.get(0).str("tool").equals("create_video") && ap.get(0).get("args").opt("as_is").isTrue(), ap);
        ok(Ap.CHATS + "/" + cid + "/answer", J.obj("approval", ap.get(0).str("id"), "how", "once"));
        c = Ap.await(cid);
        List<J> made = Support.tail(c.get("log").filter(x -> x.opt("tool").is("create_video") && x.has("ok")), 2);
        check(!made.get(0).truthy("ok") && made.get(0).str("detail").contains("Not made yet") && made.get(1).truthy("ok"), made);
        Api.delete("/api/reels/" + made.get(1).str("detail").split("Made video ", -1)[1].split(" ", -1)[0]);
        return still;
    }

    /** Reviews: the agent lists the open ones, fixes, picks with a note; it never resolves; the owner's new comment opens it again. */
    private static void reviews(String cid) {
        J rrv = ok("/api/reels", J.obj("project_id", "cinematic-nature", "title", "AP reviewed", "prompts", J.arr("a hill")));
        String rid = rrv.str("id"), base = "/api/reels/" + rid + "/reviews";
        J rv1 = ok(base, J.obj("text", "Hand floats", "clip", rrv.get("clips").get(0).str("id"), "at", 4)).get("review");
        J rv2 = ok(base, J.obj("text", "Already done")).get("review");
        ok(base + "/" + rv2.str("id"), J.obj("resolved", true));
        Ap.local(Ap.use("load_tools", J.obj("groups", J.arr("reviews"))),
                Ap.use("list_reviews", J.obj("video_id", rid)),
                Ap.use("pick_review", J.obj("video_id", rid, "review_id", rv1.str("id"), "note", "Moved the hand.")), Ap.say("Fixed."));
        J c = Ap.message(cid, "fix the reviews");
        String lr = Ap.lastOf(c, "list_reviews").str("detail");
        check(lr.contains("Hand floats") && !lr.contains("Already done"), Support.head(lr, 300));
        J got = Api.get(base).get("reviews");
        J one = got.byId(rv1.str("id"));
        check(one.str("status").equals("picked") && !one.truthy("resolved") && one.get("comments").get(0).str("by").equals("agent") && one.get("comments").get(0).str("text").equals("Moved the hand."), one);
        check(got.byId(rv2.str("id")).str("status").equals("resolved"));
        Api.delete("/api/reels/" + rid);
    }
}
