package pixelstudios.web.scenes;

import pixelstudios.web.catalog.Calls;
import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.JsonValue;

import java.util.List;
import java.util.Set;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: scenes. */
final class ScenesTests {
    private ScenesTests() {}

    /**
     * Scenes with narration, on-screen text, camera, length and maker; a video's voice & style, falling back to its
     * project's; scripts in AI Scripts carrying all of it (and their characters, places and things).
     */
    static void scenes(TestContext ctx) {
        JsonValue options = state().get("render_options");
        // (2027-01-02) only the languages are left, from configs/lists/languages.json, as before; the old suggestions are gone,
        // and the old voice names, "custom" and any music mood or camera text are still taken (below)
        eq(options.get("languages").toString(), JsonValue.arr(JsonValue.arr("en", "English"), JsonValue.arr("hi", "Hindi"), JsonValue.arr("hinglish", "Hinglish")).toString());
        check(List.of("voices", "music_moods", "cameras", "makers").stream().noneMatch(options::contains), options);
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "Sc", "topic", "t", "site", "kling", "format", "vertical"));
        String pid = p.str("id");
        for (JsonValue bad : JsonValue.arr(JsonValue.obj("language", "fr"), JsonValue.obj("subtitles", "yes"), JsonValue.obj("maker", "paint"), JsonValue.obj("maker", "site:nope"), JsonValue.obj("voice", "x".repeat(81)))) {
            JsonValue body = JsonValue.obj("id", pid);
            for (String k : bad.keys()) body.put(k, bad.get(k));
            check(Calls.post("/api/projects", body) == 400, bad);
        }
        ok("/api/projects", JsonValue.obj("id", pid, "language", "hinglish", "voice", "Studio voice (female)", "subtitles", false, "template", "Story card",
                "music_mood", "Calm", "maker", "render", "camera", "Slow push-in"));
        // a video follows its project, then has its own
        JsonValue r = ok("/api/reels", JsonValue.obj("project_id", pid, "title", "Plain", "prompts", JsonValue.arr("a cat")));
        String rid = r.str("id");
        JsonValue ss = r.get("setup");
        check(ss.str("language").equals("hinglish") && ss.get("subtitles").isFalse() && ss.str("maker").equals("render") && ss.str("camera").equals("Slow push-in"), ss);
        JsonValue first = r.get("clips").get(0);
        check(first.str("maker_effective").equals("render") && first.str("camera_effective").equals("Slow push-in"));
        check(first.str("full_prompt").contains("Camera: Slow push-in"));
        JsonValue r2 = ok("/api/reels/" + rid, JsonValue.obj("language", "hi", "maker", "site:pika", "subtitles", true));
        check(r2.get("setup").str("language").equals("hi") && r2.get("setup").str("maker").equals("site:pika") && r2.get("setup").str("voice").equals("Studio voice (female)"));
        check(Calls.post("/api/reels/" + rid, JsonValue.obj("language", "de")) == 400);
        ok("/api/reels/" + rid, JsonValue.obj("language", null));
        eq(reel(rid).get("setup").get("language"), "hinglish");
        // a scene's own fields
        String clip = "/api/reels/" + rid + "/clips/" + first.str("id");
        for (JsonValue bad : JsonValue.arr(JsonValue.obj("length", 0), JsonValue.obj("length", "5"), JsonValue.obj("maker", "x"), JsonValue.obj("on_screen_text", "x".repeat(301))))
            check(Calls.post(clip, bad) == 400, bad);
        JsonValue c = ok(clip, JsonValue.obj("narration", "यह एक बिल्ली है. It's a cat.", "on_screen_text", "MEOW", "camera", "Pan left", "length", 4.5, "maker", "custom"));
        check(c.str("narration").startsWith("यह") && c.str("camera_effective").equals("Pan left") && c.str("maker_effective").equals("custom") && c.get("length").is(4.5));
        c = ok(clip, JsonValue.obj("camera", null, "maker", ""));
        check(!c.has("camera") && !c.has("maker") && c.str("camera_effective").equals("Slow push-in"));
        // a new video from scene objects, with its story items matched by name (the project's common ones too)
        JsonValue hero = ok("/api/projects/" + pid + "/images", JsonValue.obj("kind", "character", "name", "Radha", "notes", "blue saree"));
        JsonValue v = storyVideo(pid, hero);
        scripts(pid, hero);
        cameraMoves(pid);
        for (String x : List.of(v.str("id"), rid)) Api.delete("/api/reels/" + x);
        Api.delete("/api/projects/" + pid);
    }

    /** One camera setting (2026-12-27): a video's default move goes to its new scenes, the move writes itself into the prompt, typed words follow it. */
    private static void cameraMoves(String pid) {
        JsonValue v = ok("/api/reels", JsonValue.obj("project_id", pid, "title", "Camera", "template", "story-card", "camera", "pull-out",
                "prompts", JsonValue.arr("a hill", JsonValue.obj("visual", "a lake", "camera", "drone shot circling"))));
        String rid = v.str("id"), first = "/api/reels/" + rid + "/clips/" + reel(rid).get("clips").get(0).str("id");
        JsonValue clips = reel(rid).get("clips");
        check(clips.get(0).get("overrides").str("camera").equals("pull-out") && clips.get(0).str("camera_effective").isEmpty(), clips.get(0));
        check(clips.get(0).str("full_prompt").endsWith("Camera: slow pull-out"), clips.get(0).str("full_prompt"));
        check(clips.get(1).str("full_prompt").endsWith("Camera: slow pull-out, drone shot circling"), clips.get(1).str("full_prompt"));
        ok("/api/reels/" + rid, JsonValue.obj("camera", "camera-pan"));   // another default: the scenes there are keep theirs
        check(reel(rid).get("clips").get(0).get("overrides").str("camera").equals("pull-out"));
        JsonValue c = ok(first, JsonValue.obj("overrides", JsonValue.obj("camera", "camera-still")));
        check(c.str("full_prompt").endsWith("Camera: still, no camera move"), c.str("full_prompt"));
        c = ok(first, JsonValue.obj("overrides", JsonValue.obj()));   // as its template: a slow push-in
        check(c.str("full_prompt").endsWith("Camera: slow push-in"), c.str("full_prompt"));
        Api.delete("/api/reels/" + rid);
    }

    private static JsonValue storyVideo(String pid, JsonValue hero) {
        JsonValue v = ok("/api/reels", JsonValue.obj("project_id", pid, "title", "Story", "language", "hi",
                "images", JsonValue.arr(JsonValue.obj("kind", "place", "name", "Vrindavan", "notes", "forest by the river")),
                "prompts", JsonValue.arr(JsonValue.obj("visual", "Radha walks to the river", "narration", "राधा नदी की ओर चलती है।", "characters", JsonValue.arr("radha"), "places", "Vrindavan",
                                "camera", "Slow push-in", "length", 5, "maker", "render"),
                        JsonValue.obj("visual", "a flute on the grass", "things", JsonValue.arr("Flute"), "on_screen_text", "The flute"), "plain idea")));
        JsonValue full = reel(v.str("id"));
        JsonValue items = JsonValue.obj();
        for (JsonValue x : full.get("images")) items.put(x.str("name"), x.str("id"));
        check(!full.has("story") && items.keys().equals(Set.of("Vrindavan", "Flute")), items);
        JsonValue clips = full.get("clips");
        check(clips.get(0).get("images").is(JsonValue.obj("place", items.str("Vrindavan"), "characters", JsonValue.arr(hero.str("id"))))
                && clips.get(1).get("images").is(JsonValue.obj("things", JsonValue.arr(items.str("Flute")))), clips.map(c -> c.opt("images")));
        check(!clips.any(c -> c.has("image_refs")));
        check(clips.get(0).str("narration").startsWith("राधा") && clips.get(0).get("length").is(5) && clips.get(2).str("prompt").equals("plain idea"));
        check(!clips.get(0).has("_names") && full.get("setup").str("language").equals("hi"));
        check(Calls.post("/api/reels", JsonValue.obj("project_id", pid, "title", "Bad", "prompts", JsonValue.arr(JsonValue.obj("visual", "x", "length", -1)))) == 400);
        return v;
    }

    /** AI Scripts: a script with scenes, settings and story items becomes such a video. */
    private static void scripts(String pid, JsonValue hero) {
        JsonValue sc = ok("/api/agent-scripts", JsonValue.obj("title", "Krishna and the flute", "project", pid, "language", "hinglish", "voice", "My own recording", "subtitles", false,
                "template", "Two characters", "music_mood", "Devotional", "maker", "render", "camera", "Orbit", "language_bad", 1,
                "images", JsonValue.arr(JsonValue.obj("kind", "character", "name", "Krishna", "notes", "blue skin, peacock feather"), JsonValue.obj("name", "")),
                "prompts", JsonValue.arr(JsonValue.obj("visual", "Krishna plays the flute", "narration", "Krishna ki bansuri…", "characters", JsonValue.arr("Krishna", "Radha"), "camera", "Slow push-in"), "cows listen")));
        check(sc.get("prompts").get(1).is("cows listen") && sc.get("prompts").get(0).get("characters").is(JsonValue.arr("Krishna", "Radha")) && sc.get("subtitles").isFalse() && sc.get("images").size() == 1, sc);
        check(ok("/api/agent-scripts", JsonValue.obj("title", "x", "language", "klingon", "prompts", JsonValue.arr("a"))).opt("language").isNull());
        JsonValue more = sc.get("prompts").copy().add(JsonValue.obj("visual", "", "narration", "the end"));
        ok("/api/agent-scripts/" + sc.str("name"), JsonValue.obj("music_mood", "Epic", "prompts", more));
        JsonValue made = ok("/api/agent-scripts/" + sc.str("name") + "/create", JsonValue.obj("project_id", pid, "stage", "script", "template", null));
        JsonValue mf = reel(made.str("id"));
        check(mf.str("music_mood").equals("Epic") && mf.str("voice").equals("My own recording") && !mf.has("template") && mf.get("setup").str("template").equals("story-card"), mf.get("setup"));
        check(mf.get("clips").size() == 3 && mf.get("clips").get(2).str("narration").equals("the end"));
        Set<String> names = Set.copyOf(mf.get("images").strs("name"));
        check(names.equals(Set.of("Krishna")) && Set.copyOf(mf.get("clips").get(0).get("images").get("characters").strs())
                .equals(Set.of(hero.str("id"), mf.get("images").find(x -> x.str("name").equals("Krishna")).str("id"))));
        Api.delete("/api/reels/" + made.str("id"));
    }
}
