package pixelstudios.web.imports;

import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;

import java.util.ArrayList;
import java.util.List;

import static testsupport.helpers.Api.newReel;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;

/** golden_f2 (a): POST /api/projects. */
final class GoldenProjects {
    private GoldenProjects() {}

    private static JsonValue o(Object... pairs) { return JsonValue.obj(pairs); }
    private static JsonValue a(Object... items) { return JsonValue.arr(items); }

    private static JsonValue rich(GoldenF2Tests.Made m, String capSite) {
        String tune = m.tune().str("id"), pop = m.pop().str("id");
        JsonValue r = o("name", "Gf2 Rich project", "topic", "golden things", "description", "A project with everything", "folder", "Gf2 Folder/Sub",
                "site", "kling", "source_url", "https://example.com/src", "credit", "Gf2 credit", "clip_length", 6, "format", "vertical",
                "prompt_prefix", "cinematic, ", "prompt_suffix", ", 4k", "caption_template", "{title} #gf2", "color", "#33aa77",
                "crop", o("top", 5, "bottom", 5, "left", 0, "right", 0),
                "crops", a(o("shape", "square", "preset", "ig-post-square", "top", 2, "bottom", 2),
                        o("shape", "custom", "width", 1000, "height", 500, "name", "Gf2 wide", "id", "gf2-wide", "lock", true),
                        o("shape", "pin", "name", "")),
                "brand", o("mark", m.mark().get("id"), "x", 85, "y", 90, "size", 20, "opacity", 100),
                "yt_thumb_style", o("color", "#ffcc00", "place", "top", "auto", true), "times", a(o("from", 0, "to", 0.5), o("from", 1, "to", 0, "end", true)),
                "audio", o("mode", "music", "pool", a(tune), "volume", 80, "fade_in", 0.5, "fade_out", 0.5, "loop", true),
                "caption_site", capSite, "thumb_mode", "pool", "thumb_pool", a(m.hero().get("id"), m.prop().get("id")),
                "yt_title_template", "{title} | Gf2", "yt_description_template", "About {title}", "yt_tags", "gf2, golden", "yt_privacy", "unlisted",
                "yt_category", "22", "yt_made_for_kids", false, "yt_synthetic", true, "accounts", o("instagram", a(), "youtube", a()),
                "language", "hinglish", "subtitles", true, "template", "story-card", "voice_style", "plain");
        r.put("templates", a("Talking character"));
        r.put("voices", a(o("name", "Narrator", "voice", "hf_alpha", "speed", 1.1, "default", true), o("name", "Kid", "style", "expressive", "language", "hi")));
        r.put("audios", a(tune, pop, tune));
        r.put("videos", a(m.sky().get("id")));
        r.put("styles", o("Gf2 Tone", m.style().get("id")));
        r.put("emotions", o("hopeful", o("speed", 1.04, "pitch", 1, "pause", 0.3)));
        return r;
    }

    private static List<JsonValue> badBodies(String mark, String otherSite) {
        JsonValue fivePins = a();
        for (int i = 0; i < 5; i++) fivePins.add(o("shape", "pin"));
        return List.of(
                o("name", "x".repeat(81)), o("name", 5), o("topic", 12), o("credit", "y".repeat(5001)), o("site", "nope-site"), o("site", otherSite),
                o("format", "square"), o("crop", o("top", "x")), o("crop", o("top", 95)), o("crop", o("top", 50, "bottom", 50)),
                o("brand", o("mark", "nope")), o("brand", o("mark", mark, "opacity", 150)), o("audio", o("mode", "loud")), o("audio", o("pool", a("nope"))),
                o("times", a(o("from", 1, "to", "x"))), o("times", "x"), o("trim", o("start", 20, "end", 0)), o("trim", o("start", -1)),
                o("language", "klingon"), o("subtitles", "maybe"), o("template", "No such tpl"), o("voice_style", "loud"),
                o("emotions", o("Bad Name", o())), o("emotions", o("x", o("speed", 5))), o("emotions", "x"),
                o("templates", a("No such tpl")), o("templates", "x"), o("voices", a(o("name", ""))), o("voices", "x"), o("styles", o("Gf2 Tone", "nope")), o("styles", "x"),
                o("audios", a("nope")), o("audios", "x"), o("videos", a("nope")),
                o("caption_site", "kling"), o("thumb_mode", "auto"), o("thumb_pool", a("nope")),
                o("crops", a(o("shape", "custom", "width", 99999, "height", 400))), o("crops", a(o("shape", "blob"))), o("crops", a(o("shape", "pin", "preset", "Bad Preset!"))),
                o("crops", a(o("shape", "pin", "name", "n".repeat(41)))), o("crops", a(o("shape", "pin", "top", 95))), o("crops", a(o("shape", "square", "name", "Sq", "left", 60, "right", 40))),
                o("crops", fivePins),
                o("yt_privacy", "secret"), o("accounts", o("instagram", a("nope"))), o("accounts", o("youtube", a("nope2"))),
                // several problems at once: the first check's message
                o("name", "x".repeat(81), "site", "nope-site", "format", "square"), o("format", "square", "brand", o("mark", "nope"), "yt_privacy", "x"),
                o("thumb_mode", "auto", "crops", a(o("shape", "blob")), "yt_privacy", "x", "accounts", o("instagram", a("nope"))),
                o("trim", o("start", 20), "language", "klingon", "templates", a("No such tpl")));
    }

    /** Makes the rich project, tries every bad body, edits it; returns its id. */
    static String run(GoldenF2Answers g, GoldenF2Tests.Made m) {
        JsonValue sites = state().get("sites");
        String capSite = sites.find(s -> s.str("kind").equals("captions")).str("id");
        String otherSite = sites.find(s -> !List.of("video", "clipping", "render", "captions").contains(s.str("kind"))).str("id");

        // ---- (a) POST /api/projects
        Http.Res res = Http.call("POST", "/api/projects", rich(m, capSite));
        check(res.status() == 200, res);
        JsonValue made = res.json();
        String pid = made.str("id");
        g.named.put(pid, "<rich-project>");
        g.put("project_new", made);
        g.put("project_new_state", state().get("projects").byId(pid));
        JsonValue errs = a();
        for (JsonValue b : badBodies(m.mark().str("id"), otherSite)) {
            for (JsonValue extra : List.of(o("id", pid), o("name", "Gf2 bad", "site", "kling"))) {
                JsonValue body = extra.copy();
                for (String k : b.keys()) body.put(k, b.get(k));
                errs.add(GoldenF2Answers.answer("POST", "/api/projects", body));
            }
        }
        errs.add(GoldenF2Answers.answer("POST", "/api/projects", o("name", "Gf2 no site")));
        g.put("project_errors", errs);
        edits(g, pid);
        return pid;
    }

    /** an edit of a project with a video: the video keeps what it had */
    private static void edits(GoldenF2Answers g, String pid) {
        JsonValue r = newReel(pid, "Gf2 frozen", List.of("one", "two"));
        g.name(r, "<frozen-reel>");
        JsonValue edit = o("id", pid, "name", "Gf2 Rich project 2", "format", "landscape", "crop", o("top", 10, "bottom", 0, "left", 3, "right", 3),
                "brand", o("off", true), "language", "en", "subtitles", false, "voice_style", "expressive", "template", "talking-character",
                "templates", a("Story card"), "voices", a(), "emotions", null, "thumb_mode", "none", "yt_thumb_style", o("color", "#000000", "place", "bottom"),
                "trim", o("start", 1, "end", 2), "folder", "Gf2 Other", "audios", a(), "styles", o(), "crops", a());
        g.put("project_edit", ok("/api/projects", edit));
        g.put("project_edit_reel", reel(r.str("id")));
        g.put("project_edit_trim_only", ok("/api/projects", o("id", pid, "trim", o("start", 2, "end", 3), "thumb_mode", "template")));
        g.put("project_edit_noop", ok("/api/projects", o("id", pid)));
        // a new project with only a name and a site (its site's crop and trims), and with an all-zero crop
        List<String> names = new ArrayList<>(List.of("project_min", "project_zero_crop"));
        List<JsonValue> bodies = List.of(o("name", "Gf2 Min", "site", "kling", "format", "landscape"),
                o("name", "Gf2 Zero", "site", "kling", "crop", o("top", 0, "bottom", 0, "left", 0, "right", 0), "trim", o("start", 1, "end", 1)));
        for (int i = 0; i < names.size(); i++) {
            JsonValue d = ok("/api/projects", bodies.get(i));
            g.name(d, "<" + names.get(i) + ">");
            g.put(names.get(i), d);
            testsupport.helpers.Api.delete("/api/projects/" + d.str("id"));
        }
    }
}
