package pixelstudios.web.scenes;

import pixelstudios.web.catalog.Calls;
import testsupport.helpers.Api;
import testsupport.helpers.Ctx;
import testsupport.helpers.J;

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
    static void scenes(Ctx ctx) {
        J options = state().get("render_options");
        check(List.of("voices", "music_moods", "cameras", "languages", "makers").stream().allMatch(options::contains), options);
        J p = ok("/api/projects", J.obj("name", "Sc", "topic", "t", "site", "kling", "format", "vertical"));
        String pid = p.str("id");
        for (J bad : J.arr(J.obj("language", "fr"), J.obj("subtitles", "yes"), J.obj("maker", "paint"), J.obj("maker", "site:nope"), J.obj("voice", "x".repeat(81)))) {
            J body = J.obj("id", pid);
            for (String k : bad.keys()) body.put(k, bad.get(k));
            check(Calls.post("/api/projects", body) == 400, bad);
        }
        ok("/api/projects", J.obj("id", pid, "language", "hinglish", "voice", "Studio voice (female)", "subtitles", false, "template", "Story card",
                "music_mood", "Calm", "maker", "render", "camera", "Slow push-in"));
        // a video follows its project, then has its own
        J r = ok("/api/reels", J.obj("project_id", pid, "title", "Plain", "prompts", J.arr("a cat")));
        String rid = r.str("id");
        J ss = r.get("setup");
        check(ss.str("language").equals("hinglish") && ss.get("subtitles").isFalse() && ss.str("maker").equals("render") && ss.str("camera").equals("Slow push-in"), ss);
        J first = r.get("clips").get(0);
        check(first.str("maker_effective").equals("render") && first.str("camera_effective").equals("Slow push-in"));
        check(first.str("full_prompt").contains("Camera: Slow push-in"));
        J r2 = ok("/api/reels/" + rid, J.obj("language", "hi", "maker", "site:pika", "subtitles", true));
        check(r2.get("setup").str("language").equals("hi") && r2.get("setup").str("maker").equals("site:pika") && r2.get("setup").str("voice").equals("Studio voice (female)"));
        check(Calls.post("/api/reels/" + rid, J.obj("language", "de")) == 400);
        ok("/api/reels/" + rid, J.obj("language", null));
        eq(reel(rid).get("setup").get("language"), "hinglish");
        // a scene's own fields
        String clip = "/api/reels/" + rid + "/clips/" + first.str("id");
        for (J bad : J.arr(J.obj("length", 0), J.obj("length", "5"), J.obj("maker", "x"), J.obj("on_screen_text", "x".repeat(301))))
            check(Calls.post(clip, bad) == 400, bad);
        J c = ok(clip, J.obj("narration", "यह एक बिल्ली है. It's a cat.", "on_screen_text", "MEOW", "camera", "Pan left", "length", 4.5, "maker", "custom"));
        check(c.str("narration").startsWith("यह") && c.str("camera_effective").equals("Pan left") && c.str("maker_effective").equals("custom") && c.get("length").is(4.5));
        c = ok(clip, J.obj("camera", null, "maker", ""));
        check(!c.has("camera") && !c.has("maker") && c.str("camera_effective").equals("Slow push-in"));
        // a new video from scene objects, with its story items matched by name (the project's common ones too)
        J hero = ok("/api/projects/" + pid + "/images", J.obj("kind", "character", "name", "Radha", "notes", "blue saree"));
        J v = storyVideo(pid, hero);
        scripts(pid, hero);
        for (String x : List.of(v.str("id"), rid)) Api.delete("/api/reels/" + x);
        Api.delete("/api/projects/" + pid);
    }

    private static J storyVideo(String pid, J hero) {
        J v = ok("/api/reels", J.obj("project_id", pid, "title", "Story", "language", "hi",
                "images", J.arr(J.obj("kind", "place", "name", "Vrindavan", "notes", "forest by the river")),
                "prompts", J.arr(J.obj("visual", "Radha walks to the river", "narration", "राधा नदी की ओर चलती है।", "characters", J.arr("radha"), "places", "Vrindavan",
                                "camera", "Slow push-in", "length", 5, "maker", "render"),
                        J.obj("visual", "a flute on the grass", "things", J.arr("Flute"), "on_screen_text", "The flute"), "plain idea")));
        J full = reel(v.str("id"));
        J items = J.obj();
        for (J x : full.get("images")) items.put(x.str("name"), x.str("id"));
        check(!full.has("story") && items.keys().equals(Set.of("Vrindavan", "Flute")), items);
        J clips = full.get("clips");
        check(clips.get(0).get("images").is(J.obj("place", items.str("Vrindavan"), "characters", J.arr(hero.str("id"))))
                && clips.get(1).get("images").is(J.obj("things", J.arr(items.str("Flute")))), clips.map(c -> c.opt("images")));
        check(!clips.any(c -> c.has("image_refs")));
        check(clips.get(0).str("narration").startsWith("राधा") && clips.get(0).get("length").is(5) && clips.get(2).str("prompt").equals("plain idea"));
        check(!clips.get(0).has("_names") && full.get("setup").str("language").equals("hi"));
        check(Calls.post("/api/reels", J.obj("project_id", pid, "title", "Bad", "prompts", J.arr(J.obj("visual", "x", "length", -1)))) == 400);
        return v;
    }

    /** AI Scripts: a script with scenes, settings and story items becomes such a video. */
    private static void scripts(String pid, J hero) {
        J sc = ok("/api/agent-scripts", J.obj("title", "Krishna and the flute", "project", pid, "language", "hinglish", "voice", "My own recording", "subtitles", false,
                "template", "Two characters", "music_mood", "Devotional", "maker", "render", "camera", "Orbit", "language_bad", 1,
                "images", J.arr(J.obj("kind", "character", "name", "Krishna", "notes", "blue skin, peacock feather"), J.obj("name", "")),
                "prompts", J.arr(J.obj("visual", "Krishna plays the flute", "narration", "Krishna ki bansuri…", "characters", J.arr("Krishna", "Radha"), "camera", "Slow push-in"), "cows listen")));
        check(sc.get("prompts").get(1).is("cows listen") && sc.get("prompts").get(0).get("characters").is(J.arr("Krishna", "Radha")) && sc.get("subtitles").isFalse() && sc.get("images").size() == 1, sc);
        check(ok("/api/agent-scripts", J.obj("title", "x", "language", "klingon", "prompts", J.arr("a"))).opt("language").isNull());
        J more = sc.get("prompts").copy().add(J.obj("visual", "", "narration", "the end"));
        ok("/api/agent-scripts/" + sc.str("name"), J.obj("music_mood", "Epic", "prompts", more));
        J made = ok("/api/agent-scripts/" + sc.str("name") + "/create", J.obj("project_id", pid, "stage", "script", "template", null));
        J mf = reel(made.str("id"));
        check(mf.str("music_mood").equals("Epic") && mf.str("voice").equals("My own recording") && !mf.has("template") && mf.get("setup").str("template").equals("story-card"), mf.get("setup"));
        check(mf.get("clips").size() == 3 && mf.get("clips").get(2).str("narration").equals("the end"));
        Set<String> names = Set.copyOf(mf.get("images").strs("name"));
        check(names.equals(Set.of("Krishna")) && Set.copyOf(mf.get("clips").get(0).get("images").get("characters").strs())
                .equals(Set.of(hero.str("id"), mf.get("images").find(x -> x.str("name").equals("Krishna")).str("id"))));
        Api.delete("/api/reels/" + made.str("id"));
    }
}
