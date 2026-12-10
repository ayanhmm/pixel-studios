package pixelstudios.web.imports;

import testsupport.helpers.J;

import static testsupport.helpers.Api.newReel;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.state;

/** golden_f2 (b): importing a video into an existing one, and a new video from JSON. */
final class GoldenVideos {
    private GoldenVideos() {}

    /** The video the document is imported into, and the document. */
    record Target(String rid, J doc) {}

    private static J o(Object... pairs) { return J.obj(pairs); }
    private static J a(Object... items) { return J.arr(items); }

    /** Name a video's clips that don't have a name yet: prefix0, prefix1… */
    private static void nameClips(Gf2 g, String rid, String prefix) {
        int i = 0;
        for (J c : reel(rid).get("clips")) g.nameNew(c, "<" + prefix + i++ + ">");
    }

    private static void nameCards(Gf2 g, String rid, String images, String videos) {
        for (J x : reel(rid).get("images")) g.nameNew(x, "<" + images + ":" + x.str("name") + ">");
        for (J x : reel(rid).get("videos")) g.nameNew(x, "<" + videos + ":" + x.str("name") + ">");
    }

    /** importing a video into an existing one: check only */
    static Target check(Gf2 g, GoldenF2Tests.Made m, String pid) {
        ok("/api/projects", o("id", pid, "voices", a(o("name", "Narrator", "voice", "hf_alpha", "default", true), o("name", "Kid", "style", "expressive"))));
        J pimg = ok("/api/projects/" + pid + "/images", o("kind", "character", "name", "Gf2 Common", "notes", "the project's own"));
        g.name(pimg, "<common>");
        J voices = state().get("projects").byId(pid).get("voices");
        for (J v : voices) g.name(v, "<voice:" + v.str("name") + ">");
        J rv = newReel(pid, "Gf2 target", java.util.List.of("first", "second", "third"));
        String rid = rv.str("id");
        g.name(rv, "<target-reel>");
        int i = 0;
        for (J c : rv.get("clips")) g.name(c, "<clip" + i++ + ">");
        J vdoc = GoldenVideoDoc.make(m, rv.get("clips").get(2).str("id"));
        String path = "/api/reels/" + rid + "/import";
        g.put("video_check", ok(path, o("doc", vdoc)));
        g.put("video_check_choices", ok(path, o("doc", vdoc, "choices", o(
                "setup.template", "skip", "templates[2]", "skip", "images[1].picture", "skip-item", "images[2].picture", m.twin2().get("id"),
                "scenes[0].image_refs[1]", "skip", "scenes[0].template", "skip", "background_music", m.tune().get("id"), "nonsense", "x", "images[3].picture", "nope-choice"))));
        g.put("video_check_append", ok(path, o("doc", vdoc, "mode", "append", "remove_extra", true)));
        g.put("video_check_text", ok(path, o("doc", o("title", 5, "script", a("x"), "setup", "x", "templates", "x", "videos", "x",
                "background_music", 3, "audio", "x", "images", "x", "scenes", "x", "crop", null, "captions", null).toString())));
        J many = a();
        for (int k = 0; k < 201; k++) many.add(o());
        g.put("video_check_more", ok(path, o("doc", o("title", "  ", "script", "s".repeat(100001), "background_music", null, "audio", null,
                "brand", null, "captions", "site", "images", a(), "scenes", many))));
        J errors = a();
        for (J b : java.util.List.of(o("doc", "{not json"), o("doc", a(1, 2)), o("doc", o(), "mode", "replace"), o("doc", "x".repeat(2_000_001)), o()))
            errors.add(Gf2.answer("POST", path, b));
        g.put("video_check_errors", errors);
        return new Target(rid, vdoc);
    }

    /** apply: the video as the import leaves it */
    static void apply(Gf2 g, GoldenF2Tests.Made m, Target t) {
        String rid = t.rid(), path = "/api/reels/" + rid + "/import";
        J a1 = ok(path, o("doc", t.doc(), "apply", true, "choices", o("scenes[0].image_refs[1]", "skip", "images[2].picture", m.twin2().get("id"))));
        nameCards(g, rid, "img", "vcard");
        nameClips(g, rid, "newclip");
        g.put("video_apply", a1);
        g.put("video_apply_reel", reel(rid));
        g.put("video_apply_export", testsupport.helpers.Api.get("/api/reels/" + rid + "/export"));
        J a2 = ok(path, o("doc", o("scenes", a(o("id", reel(rid).get("clips").get(1).get("id"), "prompt", "kept"), "extra one")), "apply", true, "remove_extra", true));
        nameClips(g, rid, "newclip-b");
        g.put("video_apply_remove", a2);
        J a3 = ok(path, o("doc", o("scenes", a("appended"), "title", "Gf2 Appended"), "apply", true, "mode", "append"));
        nameClips(g, rid, "newclip-c");
        g.put("video_apply_append", a3);
    }

    /** a new video from JSON (POST /api/reels/import) */
    static void newVideo(Gf2 g, String pid, J vdoc) {
        J ndoc = vdoc.without("scenes");
        J scenes = a();
        for (int i = 1; i < vdoc.get("scenes").size(); i++) scenes.add(vdoc.get("scenes").get(i));
        ndoc.put("scenes", scenes);
        g.put("new_video_check", ok("/api/reels/import", o("project_id", pid, "doc", ndoc)));
        J errors = a();
        for (J b : java.util.List.of(o("doc", o()), o("project_id", pid, "doc", "{x"), o("project_id", pid, "doc", 3),
                o("project_id", pid, "doc", o("format", "pixel-studios-project"))))
            errors.add(Gf2.answer("POST", "/api/reels/import", b));
        g.put("new_video_errors", errors);
        J nv = ok("/api/reels/import", o("project_id", pid, "doc", ndoc, "apply", true));
        String rid = nv.get("reel").str("id");
        g.named.put(rid, "<new-video>");
        nameCards(g, rid, "nimg", "nvcard");
        nameClips(g, rid, "nclip");
        g.put("new_video_apply", nv);
    }
}
