package addontests.autopilot;

import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.JsonValue;

import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;

/** Part of the autopilot group: caps, rules, saved prompts, drafts that are written again, reviews. */
final class AutopilotRules {
    private AutopilotRules() {}

    /** What the next parts carry on with: the chat, the second local provider and a draft whose characters don't move. */
    record Made(String cid, JsonValue loc2, JsonValue still) {}

    private static JsonValue caps(Object chatTokens) { return JsonValue.obj("chat_tokens", chatTokens, "day_tokens", 0, "chat_money", 0, "day_money", 0); }

    private static JsonValue create(String draft, Object... more) {
        JsonValue a = JsonValue.obj("draft_id", draft, "project_id", "cinematic-nature");
        for (int i = 0; i < more.length; i += 2) a.put((String) more[i], more[i + 1]);
        return AutopilotChats.use("create_video", a);
    }

    private static boolean switched(JsonValue chat, String why) { return chat.get("log").any(x -> x.str("kind").equals("switch") && x.str("text").contains(why)); }

    static Made rulesAndReviews(JsonValue gem) {
        // 5. caps: a chat over its token cap stops
        ok(AutopilotChats.SETTINGS, JsonValue.obj("caps", caps(50)));
        AutopilotChats.local(AutopilotChats.say("one"), AutopilotChats.say("two"));
        JsonValue c = AutopilotChats.chat("first");
        c = AutopilotChats.message(c.str("id"), "second");
        List<JsonValue> end = Support.tail(c.get("log").list(), 2);
        check(List.of("stopped", "failed").contains(c.str("state")) && JsonValue.of(end).toString().toLowerCase().contains("cap"), end);
        ok(AutopilotChats.SETTINGS, JsonValue.obj("caps", caps(0)));

        // 5b. (2026-12-09) rules for every chat, saved prompts, a bad answer moving on, changed values and a reason on a
        // card, a money cap leaving paid models out, the paid card's cost
        ok(AutopilotChats.SETTINGS, JsonValue.obj("rules", "Videos are 30 seconds. RULE-MARK."));
        check(Api.get("/api/autopilot").str("rules").startsWith("Videos are 30 seconds"));
        for (JsonValue bad : List.of(JsonValue.arr(JsonValue.obj("name", "Bad Name", "text", "x")), JsonValue.arr(JsonValue.obj("name", "a", "text", "")), JsonValue.arr(JsonValue.obj("name", "a", "text", "x"), JsonValue.obj("name", "a", "text", "y"))))
            check(Support.status("POST", AutopilotChats.SETTINGS, JsonValue.obj("prompts", bad)) == 400, bad);
        check(ok(AutopilotChats.SETTINGS, JsonValue.obj("prompts", JsonValue.arr(JsonValue.obj("name", "Short", "text", "A video about {topic}.")))).get("settings").get("prompts")
                .is(JsonValue.arr(JsonValue.obj("name", "short", "text", "A video about {topic}."))));
        JsonValue loc2 = ok("/api/autopilot/providers", JsonValue.obj("name", "Here2", "style", "openai", "url", "http://127.0.0.1:" + testsupport.helpers.TestEnvironment.AP_LOCAL + "/v1",
                "models", JsonValue.arr(JsonValue.obj("id", "fake-big")))).get("provider");
        JsonValue both = JsonValue.arr(loc2.str("id") + "/fake-big", gem.str("id") + "/fake-gem");
        ok(AutopilotChats.SETTINGS, JsonValue.obj("jobs", JsonValue.obj("talking", both, "writing", both)));
        AutopilotChats.local(AutopilotChats.say(""), AutopilotChats.say("Fallback worked."));
        c = AutopilotChats.chat("hi");
        String cid = c.str("id");
        check(AutopilotChats.body(0).toString().contains("RULE-MARK"), "the rules reach the model");
        check(AutopilotChats.lastEntry(c).str("text").equals("Fallback worked.") && switched(c, "empty answer"), Support.tail(c.get("log").list(), 3));
        // the writing model gives no JSON: the next one writes it
        AutopilotChats.local(AutopilotMaking.write("sea"), AutopilotChats.say("not a document"),
                AutopilotChats.say(JsonValue.obj("title", "Sea", "scenes", JsonValue.arr(JsonValue.obj("prompt", "waves"))).toString()), AutopilotChats.say("Drafted."));
        c = AutopilotChats.message(cid, "write one");
        check(c.get("drafts").size() == 1 && switched(c, "JSON document"), Support.tail(c.get("log").list(), 4));
        emojiIcon(cid);
        JsonValue still = stillDraft(cid);
        reviews(cid);
        return new Made(cid, loc2, still);
    }

    /**
     * (2026-12-09, the owner) a draft using an emoji-like "(bold)" icon is written again without it; a made-up voice model
     * ("lm-goonj") becomes the real voice model it names.
     */
    private static void emojiIcon(String cid) {
        JsonValue icon = ok("/api/images/code", JsonValue.obj("name", "AP scale (bold)", "svg", "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><circle cx=\"5\" cy=\"5\" r=\"4\"/></svg>", "tags", "thing, bold"));
        JsonValue state = AutopilotChats.state();
        List<JsonValue> vms = state.has("local_models") ? state.get("local_models").filter(m -> m.opt("role").is("voice")) : List.of();
        String model = "lm-" + (vms.isEmpty() ? "x" : vms.get(0).str("name").strip().split("\\s+")[0].toLowerCase());
        JsonValue withIcon = JsonValue.obj("title", "Scales", "voices", JsonValue.arr(JsonValue.obj("name", "N", "model", model, "default", true)),
                "scenes", JsonValue.arr(JsonValue.obj("prompt", "balance", "images", JsonValue.obj("things", JsonValue.arr("AP scale (bold)")))));
        AutopilotChats.local(AutopilotMaking.write("balance"), AutopilotChats.say(withIcon.toString()),
                AutopilotChats.say(withIcon.with("scenes", JsonValue.arr(JsonValue.obj("prompt", "balance, two hands weighing"))).toString()), AutopilotChats.say("Drafted."));
        JsonValue c = AutopilotChats.message(cid, "write the balance one");
        String w = AutopilotChats.lastOf(c, "write_video_document").str("detail");
        String sent = AutopilotChats.allSent();
        check(sent.contains("emoji-like icons the owner doesn't want: AP scale (bold)") && !w.contains("[icon]") && !w.contains("still uses emoji-like"), Support.head(w, 400));
        check(sent.contains("No emoji-like pictures") && sent.contains("icon = emoji-like"), "the writer is told, and the list marks them");
        if (!vms.isEmpty())
            check(w.contains("Voice models corrected to real ones") && w.contains(vms.get(0).str("id")), Support.head(w, 400));
        Api.delete("/api/images/" + icon.str("id"));
    }

    /** (2026-12-09) a draft whose characters don't move isn't made into a video unless the owner asked for it (as_is). */
    private static JsonValue stillDraft(String cid) {
        JsonValue still = JsonValue.obj("title", "Still", "images", JsonValue.arr(JsonValue.obj("name", "AP walker", "kind", "character", "notes", "a walker")),
                "scenes", JsonValue.arr(JsonValue.obj("prompt", "a walk", "images", JsonValue.obj("characters", JsonValue.arr("AP walker")))));
        AutopilotChats.local(AutopilotMaking.write("walk"), AutopilotChats.say(still.toString()), AutopilotChats.say(still.toString()), AutopilotChats.say("Drafted."));
        JsonValue c = AutopilotChats.message(cid, "write the walk");
        String w = AutopilotChats.lastOf(c, "write_video_document").str("detail");
        check(w.contains("don't move or act"), Support.head(w, 300));
        String dr = w.split("Draft ", -1)[1].split(":", -1)[0];
        AutopilotChats.local(create(dr), create(dr, "as_is", true), AutopilotChats.say("Made."));
        c = AutopilotChats.message(cid, "make it");
        List<JsonValue> ap = AutopilotChats.open(c);   // as_is is the owner's to give: it asks even though creating is allowed
        check(!ap.isEmpty() && ap.get(0).str("tool").equals("create_video") && ap.get(0).get("args").opt("as_is").isTrue(), ap);
        ok(AutopilotChats.CHATS + "/" + cid + "/answer", JsonValue.obj("approval", ap.get(0).str("id"), "how", "once"));
        c = AutopilotChats.await(cid);
        List<JsonValue> made = Support.tail(c.get("log").filter(x -> x.opt("tool").is("create_video") && x.has("ok")), 2);
        check(!made.get(0).truthy("ok") && made.get(0).str("detail").contains("Not made yet") && made.get(1).truthy("ok"), made);
        Api.delete("/api/reels/" + made.get(1).str("detail").split("Made video ", -1)[1].split(" ", -1)[0]);
        return still;
    }

    /** Reviews: the agent lists the open ones, fixes, picks with a note; it never resolves; the owner's new comment opens it again. */
    private static void reviews(String cid) {
        JsonValue rrv = ok("/api/reels", JsonValue.obj("project_id", "cinematic-nature", "title", "AP reviewed", "prompts", JsonValue.arr("a hill")));
        String rid = rrv.str("id"), base = "/api/reels/" + rid + "/reviews";
        JsonValue rv1 = ok(base, JsonValue.obj("text", "Hand floats", "clip", rrv.get("clips").get(0).str("id"), "at", 4)).get("review");
        JsonValue rv2 = ok(base, JsonValue.obj("text", "Already done")).get("review");
        ok(base + "/" + rv2.str("id"), JsonValue.obj("resolved", true));
        AutopilotChats.local(AutopilotChats.use("load_tools", JsonValue.obj("groups", JsonValue.arr("reviews"))),
                AutopilotChats.use("list_reviews", JsonValue.obj("video_id", rid)),
                AutopilotChats.use("pick_review", JsonValue.obj("video_id", rid, "review_id", rv1.str("id"), "note", "Moved the hand.")), AutopilotChats.say("Fixed."));
        JsonValue c = AutopilotChats.message(cid, "fix the reviews");
        String lr = AutopilotChats.lastOf(c, "list_reviews").str("detail");
        check(lr.contains("Hand floats") && !lr.contains("Already done"), Support.head(lr, 300));
        JsonValue got = Api.get(base).get("reviews");
        JsonValue one = got.byId(rv1.str("id"));
        check(one.str("status").equals("picked") && !one.truthy("resolved") && one.get("comments").get(0).str("by").equals("agent") && one.get("comments").get(0).str("text").equals("Moved the hand."), one);
        check(got.byId(rv2.str("id")).str("status").equals("resolved"));
        Api.delete("/api/reels/" + rid);
    }
}
