package addontests.autopilot;

import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Part of the autopilot group, 4b (2026-12-09, owner: "all functionalities that the website provides") the route tools: a
 * drawing, a template, a movement, a watermark given that picture (sent as an upload), an idea, a scene changed and
 * copied, a voice preset, a film project; an id with a slash is refused before any route; the writing model gets the
 * studio's resources.
 */
final class AutopilotRouteToolsTests {
    private AutopilotRouteToolsTests() {}

    private static final String SVG = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><circle cx=\"5\" cy=\"5\" r=\"4\" fill=\"gold\"/></svg>";
    private static final String ABOUT = "A test drawing made by the Auto-pilot test, used to check the details.";

    private static JsonValue draw(String name, String... tags) { return AutopilotChats.use("draw_picture", JsonValue.obj("name", name, "svg", SVG, "description", ABOUT, "tags", JsonValue.of(List.of(tags)))); }

    private static List<JsonValue> pictures(String name) { return AutopilotChats.state().get("images").filter(i -> i.str("name").equals(name)); }

    static void routeTools() {
        ok(AutopilotChats.SETTINGS, JsonValue.obj("permissions", JsonValue.obj("deleting", "allowed")));
        JsonValue rv = ok("/api/reels", JsonValue.obj("project_id", "cinematic-nature", "title", "AP routes", "prompts", JsonValue.arr("Hills", "River")));
        String rid = rv.str("id"), scene = rv.get("clips").get(0).str("id");
        JsonValue wm0 = ok("/api/watermarks", JsonValue.obj("name", "AP mark", "kind", "text", "text", "@ap"));
        AutopilotChats.local(draw("AP sun", "thing", "sun"),
                AutopilotChats.use("save_template", JsonValue.obj("fields", JsonValue.obj("from", "story-card", "name", "AP card"))),
                AutopilotChats.use("save_movement", JsonValue.obj("fields", JsonValue.obj("name", "AP bob", "steps", JsonValue.arr(JsonValue.obj("part", "body", "kind", "bob", "amount", 0.3))))),
                AutopilotChats.use("add_idea", JsonValue.obj("fields", JsonValue.obj("title", "AP idea"))),
                AutopilotChats.use("change_scene", JsonValue.obj("video_id", rid, "scene_id", scene, "fields", JsonValue.obj("narration", "ZZ said."))),
                AutopilotChats.use("duplicate_scene", JsonValue.obj("video_id", rid, "scene_id", scene)),
                AutopilotChats.use("save_voice_preset", JsonValue.obj("fields", JsonValue.obj("name", "AP deep", "voice", JsonValue.obj("pitch", -3)))),
                AutopilotChats.use("new_film_project", JsonValue.obj("name", "AP cut", "ratio", "vertical")),
                AutopilotChats.use("set_video_settings", JsonValue.obj("video_id", "../x", "fields", JsonValue.obj("title", "no"))),
                AutopilotChats.use("studio_resources", JsonValue.obj("project_id", "cinematic-nature")),
                AutopilotChats.say("Done."));
        JsonValue c3 = AutopilotChats.chat("Use the tools");
        String chat = c3.str("id");
        Map<String, JsonValue> steps = AutopilotChats.steps(c3);
        check(List.of("draw_picture", "save_template", "save_movement", "add_idea", "change_scene", "duplicate_scene", "save_voice_preset", "new_film_project", "studio_resources")
                .stream().allMatch(t -> steps.containsKey(t) && steps.get(t).truthy("ok")), steps.values());
        check(!steps.get("set_video_settings").truthy("ok") && steps.get("set_video_settings").str("detail").contains("must be an id"));
        String sent = JsonValue.of(AutopilotChats.localLog().stream().map(x -> x.get("body")).toList()).toString();
        check(steps.get("studio_resources").str("detail").contains("story-card") && sent.contains("AP sun"), "studio_resources lists the templates and the new picture");
        // (2026-12-27) and the video styles, with their settings, so an agent doesn't guess them
        check(sent.contains("## Video styles") && sent.contains("- woodcut-print: Woodcut Print") && sent.contains("shades 2–4 (3)"), "studio_resources lists the video styles with their settings");
        // (2026-12-09, found testing on FreeLLMAPI) a chat is offered the everyday tools and load_tools, not all of them; the
        // "More tools" list names the rest
        String first = AutopilotChats.body(0).toString();
        check(first.contains("\"load_tools\"") && !first.contains("\"draw_picture\"") && first.contains("More tools") && first.contains("templates:"), Support.head(first, 400));
        JsonValue sun = AutopilotChats.state().get("images").find(i -> i.str("name").equals("AP sun"));
        JsonValue rv2 = Api.get("/api/reels/" + rid);
        check(rv2.get("clips").get(0).str("narration").equals("ZZ said.") && rv2.get("clips").size() == 3, rv2.get("clips"));
        check(Support.set(c3.get("made"), "kind").containsAll(Set.of("image", "template", "movement", "idea", "video")), c3.get("made"));
        AutopilotChats.local(AutopilotChats.use("watermark_from_picture", JsonValue.obj("watermark_id", wm0.str("id"), "from_image", sun.str("id"))),
                AutopilotChats.use("delete_scene", JsonValue.obj("video_id", rid, "scene_id", rv2.get("clips").get(-1).str("id"))), AutopilotChats.say("Done."));
        c3 = AutopilotChats.message(chat, "more");
        Map<String, JsonValue> more = AutopilotChats.steps(c3);
        check(more.get("watermark_from_picture").truthy("ok") && more.get("delete_scene").truthy("ok"), more.values());
        check(AutopilotChats.state().get("watermarks").byId(wm0.str("id")).str("image").endsWith(".svg"));
        eq(Api.get("/api/reels/" + rid).get("clips").size(), 2);
        JsonValue drawn = moreTools(chat, sun.str("id"));
        cardIds(rid, scene, sun.str("id"));
        recentFeatures(rid);
        ok(AutopilotChats.SETTINGS, JsonValue.obj("permissions", JsonValue.obj("deleting", "ask")));
        Api.delete(AutopilotChats.CHATS + "/" + chat);
        for (JsonValue m : drawn.get("made")) {
            if (m.str("kind").equals("template")) Http.call("DELETE", "/api/templates/" + m.str("id"));
            if (m.str("kind").equals("movement")) Http.call("DELETE", "/api/movements/" + m.str("id"));
            if (m.str("kind").equals("idea")) Http.call("DELETE", "/api/ideas/" + m.str("id"));
        }
        Http.call("DELETE", "/api/watermarks/" + wm0.str("id"));
        Http.call("DELETE", "/api/reels/" + rid);
        Http.call("DELETE", "/api/images/" + sun.str("id"));
    }

    /**
     * load_tools adds a group for the rest of the chat; drawing a character needs the owner's drawing guide read first;
     * read_drawing gives a drawing's SVG; search matches any word, best first. Gives the chat as it ended.
     */
    private static JsonValue moreTools(String chat, String sun) {
        JsonValue gch = ok("/api/guides", JsonValue.obj("title", "AP jointed", "group", "Characters & rigs", "when", "drawing a jointed character", "text", "ZZ-RIG-GUIDE"));
        String guide = gch.str("id");
        AutopilotChats.local(AutopilotChats.use("load_tools", JsonValue.obj("groups", JsonValue.arr("drawing", "nope"))),
                draw("AP kid", "character", "kid"),
                AutopilotChats.use("read_guide", JsonValue.obj("name", guide)),
                draw("AP kid", "character", "kid"),
                AutopilotChats.use("read_drawing", JsonValue.obj("image_id", sun)),
                AutopilotChats.use("search_catalog", JsonValue.obj("query", "zzqq AP sun")),
                draw("ap KID", "character", "kid"),
                AutopilotChats.use("look_at_picture", JsonValue.obj("image_id", sun, "question", "ok?")),
                AutopilotChats.use("try_3d_character", JsonValue.obj("spec", JsonValue.obj("saree", true, "sliders", JsonValue.obj("age", 70)))),
                AutopilotChats.use("wait_for_page_jobs", JsonValue.obj()),
                AutopilotChats.use("compose_from_shapes", JsonValue.obj("name", "AP composed", "kind", "object", "description", ABOUT, "tags", JsonValue.arr("thing", "ball"),
                        "pieces", JsonValue.arr(JsonValue.obj("pack", "objects", "category", "Things", "shape", "Ball")).toString())),
                AutopilotChats.say("Done."));
        JsonValue c3 = AutopilotChats.message(chat, "draw a kid");
        List<JsonValue> st4 = Support.tail(c3.get("log").filter(x -> x.opt("kind").is("step")), 11);
        check(st4.get(10).truthy("ok") && st4.get(10).str("detail").contains("img-"), "pieces sent as JSON text are read as a list", st4.get(10));
        check(!st4.get(8).truthy("ok") && st4.get(8).str("detail").contains("saree") && st4.get(8).str("detail").contains("sliders"), "a spec the builder doesn't know is refused, with the format", st4.get(8));
        check(st4.get(9).truthy("ok") && st4.get(9).str("detail").contains("no page jobs"), st4.get(9));
        check(!st4.get(7).str("detail").contains("Only PNG") && !st4.get(7).str("detail").contains("couldn't be drawn"), "an SVG is drawn as a picture to look at", st4.get(7));
        check(!st4.get(6).truthy("ok") && st4.get(6).str("detail").contains("already in the Catalog") && st4.get(6).str("detail").contains("change_drawing"), "one name, one picture");
        // older long tool answers and long call arguments are shortened in what is sent next (slim)
        JsonValue lastBody = AutopilotChats.body(-1);
        // (2026-12-15) 64 000, was 60 000: the tool list and standing instructions grow with each feature (semantic search,
        // PR #12, took a full run to about 60 100); what this guards is the older answers piling up.
        // (2026-12-17) 68 000: the efficiency PR's four tools (step_guide, start_video, check_built_video, undo_turn) took a
        // full run on GitHub to about 65 100, with their descriptions already cut short
        // (2026-12-23) 74 000: PRs #28 to #31 added the workflow, debugging, issue, pick_best_match and sound_check tools and their
        // standing lines; a full run on GitHub came to about 70 700 (their descriptions already cut short)
        // (2026-12-24) 78 000: the video rules in the chat, still-scene warnings and moments; a full run came to about 74 400
        // (2026-12-27) 82 000: master's Text section commit (a90a8d8b) took a full run on GitHub to 78 036, on master as on this branch
        check(lastBody.toString().contains("an older answer, shortened") || Support.asciiLength(lastBody) < 82000, Support.asciiLength(lastBody));
        check(st4.get(0).truthy("ok") && st4.get(0).str("detail").contains("drawing") && st4.get(0).str("detail").contains("nope"), st4.get(0));
        check(!st4.get(1).truthy("ok") && st4.get(1).str("detail").contains(guide) && st4.get(1).str("detail").contains("Nothing saved"), st4.get(1));
        check(st4.get(3).truthy("ok") && st4.get(3).str("detail").contains("look_at_picture"), st4.get(3));
        check(st4.get(4).truthy("ok") && st4.get(4).str("detail").contains("<svg"), st4.get(4));
        check(st4.get(5).truthy("ok") && st4.get(5).str("detail").contains("AP sun"), "any word finds it");
        check(AutopilotChats.body(-1).toString().contains("\"draw_picture\""), "the loaded group's tools are offered from then on");
        for (JsonValue i : pictures("AP composed")) Http.call("DELETE", "/api/images/" + i.str("id"));
        List<JsonValue> kid = pictures("AP kid");
        check(kid.size() == 1, kid);
        Http.call("DELETE", "/api/images/" + kid.get(0).str("id"));
        Api.delete("/api/guides/" + guide);
        return c3;
    }

    /**
     * 2026-12-15 (a supervised run: a model gave names where a scene's images take card ids, retried about ten times and
     * made a second card of the same name): lookups show the card ids; change_scene turns a name into the video's card id,
     * adds a Catalog picture as a card when it is not one yet, and a name two cards share is refused with their ids.
     */
    private static void cardIds(String rid, String scene, String sunId) {
        JsonValue forest = ok("/api/reels/" + rid + "/images", JsonValue.obj("kind", "place", "name", "AP Forest path"));
        JsonValue t1 = ok("/api/reels/" + rid + "/images", JsonValue.obj("kind", "character", "name", "AP Twin"));
        JsonValue t2 = ok("/api/reels/" + rid + "/images", JsonValue.obj("kind", "character", "name", "AP Twin"));
        AutopilotChats.local(AutopilotChats.use("search_catalog", JsonValue.obj("query", "AP sun", "video_id", rid)),
                AutopilotChats.use("change_scene", JsonValue.obj("video_id", rid, "scene_id", scene, "fields", JsonValue.obj("images", JsonValue.obj("characters", JsonValue.arr("AP Twin"))))),
                AutopilotChats.use("change_scene", JsonValue.obj("video_id", rid, "scene_id", scene, "fields", JsonValue.obj("images", JsonValue.obj("place", "ap forest PATH", "things", JsonValue.arr("AP sun"))))),
                AutopilotChats.use("search_catalog", JsonValue.obj("query", "AP sun", "video_id", rid)),
                AutopilotChats.use("open_video", JsonValue.obj("video_id", rid)),
                AutopilotChats.say("Done."));
        JsonValue c = AutopilotChats.chat("Use card names");
        List<JsonValue> st = c.get("log").filter(x -> x.opt("kind").is("step"));
        check(st.get(0).truthy("ok") && st.get(0).str("detail").contains("not a card yet: " + sunId), st.get(0));
        check(!st.get(1).truthy("ok") && st.get(1).str("detail").contains(t1.str("id")) && st.get(1).str("detail").contains(t2.str("id")), "a shared name is refused with the ids", st.get(1));
        check(st.get(2).truthy("ok"), st.get(2));
        JsonValue clip = Api.get("/api/reels/" + rid).get("clips").byId(scene);
        String thing = clip.get("images").get("things").get(0).str();
        check(clip.get("images").str("place").equals(forest.str("id")) && thing.startsWith("s-"), "names became card ids", clip.get("images"));
        check(Api.get("/api/reels/" + rid).get("images").filter(x -> x.str("name").equals("AP Forest path")).size() == 1, "no second card of that name");
        check(st.get(3).str("detail").contains("in this video as " + thing), st.get(3));
        check(st.get(4).str("detail").contains("“AP Forest path” = " + forest.str("id")), st.get(4));
        // (2026-12-24) a video's own copy of a card can be looked at under its own id
        AutopilotChats.local(AutopilotChats.use("look_at_picture", JsonValue.obj("image_id", thing, "question", "ok?")), AutopilotChats.say("Seen: a sun."), AutopilotChats.say("Done."));
        JsonValue look = Support.tail(AutopilotChats.message(c.str("id"), "look at the sun").get("log").filter(x -> x.opt("kind").is("step")), 1).get(0);
        check(look.str("tool").equals("look_at_picture") && !look.str("detail").contains("No picture") && !look.str("detail").contains("file is missing"), look);
        // ...and a project's card; one with no picture yet says so, instead of "No picture" (found in a real run)
        String pid = Api.get("/api/reels/" + rid).str("project_id"), empty = Api.ok("/api/projects/" + pid + "/images", JsonValue.obj("kind", "character", "name", "AP Karna", "notes", "a warrior")).str("id");
        AutopilotChats.local(AutopilotChats.use("look_at_picture", JsonValue.obj("image_id", empty, "question", "ok?")), AutopilotChats.say("Done."));
        look = Support.tail(AutopilotChats.message(c.str("id"), "look at Karna").get("log").filter(x -> x.opt("kind").is("step")), 1).get(0);
        check(!look.truthy("ok") && look.str("detail").contains("“AP Karna” (" + empty + ") has no picture yet"), look);
        Api.delete("/api/projects/" + pid + "/images/" + empty);
        Api.delete(AutopilotChats.CHATS + "/" + c.str("id"));
    }

    /**
     * 2026-12-16 (the owner: "verify that all the recent features are also at Auto-pilot's disposal"): the tools for the
     * warnings route, suggested sound effects, a sound's details, video cards (Add from catalog), worn props' places.
     */
    private static void recentFeatures(String rid) {
        AutopilotChats.local(AutopilotChats.use("video_warnings", JsonValue.obj("video_id", rid, "only", "video")),
                AutopilotChats.use("suggest_sound_effects", JsonValue.obj("words", JsonValue.arr("thunder", JsonValue.obj("word", "storm", "start", 1.5)))),
                AutopilotChats.use("change_audio", JsonValue.obj("audio_id", "aud-none", "fields", JsonValue.obj("triggers", JsonValue.arr("boom")))),
                AutopilotChats.use("set_video_video_card", JsonValue.obj("video_id", rid, "fields", JsonValue.obj("name", "AP moving sky", "notes", "clouds"))),
                AutopilotChats.use("set_video_video_card", JsonValue.obj("video_id", rid, "fields", JsonValue.obj("name", "AP none", "from_video", "vid-none"))),
                AutopilotChats.use("ornament_places", JsonValue.obj()),
                AutopilotChats.say("Done."));
        JsonValue c = AutopilotChats.chat("Use the recent features");
        List<JsonValue> st = c.get("log").filter(x -> x.opt("kind").is("step"));
        check(st.get(0).truthy("ok") && st.get(0).str("detail").contains("warnings"), "video_warnings reads the route", st.get(0));
        check(st.get(1).truthy("ok") && st.get(1).str("detail").contains("suggestions"), "suggest_sound_effects reads the route", st.get(1));
        check(!st.get(2).truthy("ok") && st.get(2).str("detail").contains("studio said"), "change_audio reaches the audio route", st.get(2));
        check(st.get(3).truthy("ok") && Api.get("/api/reels/" + rid).get("videos").filter(x -> x.str("name").equals("AP moving sky")).size() == 1, "a video card is made", st.get(3));
        check(!st.get(4).truthy("ok"), "from_video of a video that is not in the Catalog is refused", st.get(4));
        check(st.get(5).truthy("ok") && st.get(5).str("detail").contains("places"), "ornament_places reads the route", st.get(5));
        Api.delete(AutopilotChats.CHATS + "/" + c.str("id"));
    }
}
