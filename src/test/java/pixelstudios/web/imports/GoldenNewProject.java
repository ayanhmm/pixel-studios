package pixelstudios.web.imports;

import testsupport.helpers.J;

import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.state;

/** golden_f2 (b): a new project from JSON (POST /api/projects/import). */
final class GoldenNewProject {
    private GoldenNewProject() {}

    private static J o(Object... pairs) { return J.obj(pairs); }
    private static J a(Object... items) { return J.arr(items); }

    private static J repeat(int n) {
        J l = a();
        for (int i = 0; i < n; i++) l.add(o());
        return l;
    }

    private static J doc(GoldenF2Tests.Made m) {
        J project = o("name", "Gf2 Imported project " + "p".repeat(70), "site", "Klingg", "language", "hinglish", "subtitles", "on", "templates", a("Story card", "Nope tpl", "Storry card"),
                "format", "square", "yt_privacy", "secret", "mood", "x", "topic", 5, "description", "d", "color", "blue", "clip_length", "6", "crop", o("top", 95),
                "brand", o("mark", "nope"), "audio", o("mode", "loud"), "times", "x", "crops", repeat(5), "caption_site", "No caption site",
                "thumb_mode", "auto", "thumb_pool", a("Gf2 Hero", "Gf2 Twin", "Missing pic"), "yt_category", 22, "yt_made_for_kids", "no", "yt_synthetic", true,
                "yt_thumb_style", o("color", "#ffffff"), "accounts", o("instagram", a("nope"), "youtube", a()), "template", "Talkng character", "voice_style", "loud");
        project.put("videos", a("Gf2 Sky", "No such clip", m.sky().get("id")));
        project.put("audios", a("Gf2 Tune", "Nope sound", m.tune().get("id")));
        project.put("instructions", a(o("title", "Gf2 Rule", "text", "Be kind."), o("title", "", "text", "x")));
        project.put("voices", a(o("name", "Narrator", "default", true)));
        project.put("styles", o("Gf2 Tone", "Gf2 Calm", "Gf2 New", o("title", "Gf2 Bright", "text", "Shine."), "Gf2 Other", "Nope", "", "x", "Gf2 Bad", o("title", "", "text", "")));
        project.put("emotions", o("x", o("speed", 5)));
        return o(
                "format", "pixel-studios-projectx", "version", 1, "extra", true,
                "project", project,
                "images", a(o("name", "Hero", "kind", "character", "picture", "gf2 hero"), o("name", "Ghost", "picture", "no such pic"), "Plain", 5, o("name", ""),
                        o("name", "Wrong kind", "kind", "alien"), o("name", "Twin pic", "picture", "Gf2 Twin"), o("name", "Bad gen", "gen", o("prompt", "x", "via", "kling")),
                        o("name", "Skipped", "picture", "Zzqx none")),
                "videos", a(
                        o("title", "First", "scenes", a(o("narration", "Ek", "image_refs", a("Hero", "Nobody"), "images", o("characters", a("Hero", "Plain"), "place", "Gf2 Scape"), "voice_pick", "Narrator"), "second idea")),
                        o("title", "Parked", "stage", "script", "script", "Just a script", "scenes", a(o("length", -3, "narration", "Do")), "images", a("Hero")),
                        "not a video",
                        o("scenes", "x", "templates", a("Zzqx"))));
    }

    /** Checks and imports the project document; returns the new project's id. */
    static String run(Gf2 g, GoldenF2Tests.Made m) {
        J pdoc = doc(m);
        String path = "/api/projects/import";
        g.put("project_import_check", ok(path, o("doc", pdoc)));
        g.put("project_import_choices", ok(path, o("doc", pdoc, "choices", o("project.site", "kling", "project.images[1].picture", "skip-item",
                "videos[0].scenes[0].image_refs[1]", "skip", "project.templates[2]", "skip"))));
        J small = a();
        for (J b : List.of(
                o("doc", o("videos", a())), o("doc", o("format", "pixel-studios-video", "project", o())), o("doc", "{x"), o("doc", a(1)),
                o("doc", o("project", o("name", "", "site", "kling"))), o("doc", o("project", o("name", "X", "site", ""))), o("doc", o("project", o("name", "X", "site", "Klingg"))),
                o("doc", o("project", o("name", "X", "site", "kling"), "images", "x", "videos", "x")), o("doc", o("project", o("name", "X", "site", "kling"), "videos", repeat(201)))))
            small.add(g.norm(Gf2.answer("POST", path, b)));   // each answer on its own: its ids are numbered from 1
        g.got.put("project_import_small", small);
        J pa = ok(path, o("doc", pdoc, "apply", true, "choices", o("project.site", "kling")));
        String ppid = pa.get("project").str("id");
        g.named.put(ppid, "<imported-project>");
        J pj = state().get("projects").byId(ppid);
        if (pj.has("images"))
            for (J x : pj.get("images")) g.nameNew(x, "<pimg:" + x.str("name") + ">");
        // in the order the import says it made them: the state's newest-first order changes when they fall in different seconds
        J made = state().get("reels");
        List<J> preels = pa.get("summary").get("video_ids").map(id -> made.byId(id.str()));
        testsupport.helpers.Check.eq(made.filter(x -> x.str("project").equals(ppid)).size(), preels.size());
        for (int i = 0; i < preels.size(); i++) {
            g.nameNew(preels.get(i), "<preel" + i + ">");
            int j = 0;
            for (J c : reel(preels.get(i).str("id")).get("clips")) g.nameNew(c, "<preel" + i + "clip" + j++ + ">");
        }
        for (J s : testsupport.helpers.Api.get("/api/styles").get("styles"))
            if (s.str("header").equals("Gf2 New")) g.nameNew(s, "<new-style>");
        g.put("project_import_apply", pa);
        g.put("project_import_project", pj);
        J reels = a();
        for (J x : preels) reels.add(g.norm(reel(x.str("id"))));
        g.got.put("project_import_reels", reels);
        return ppid;
    }
}
