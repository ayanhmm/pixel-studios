package pixelstudios.web.connections;

import testsupport.helpers.J;
import testsupport.helpers.Proc;
import testsupport.helpers.Text;

import java.util.List;
import java.util.regex.Matcher;

import static pixelstudios.web.connections.LocalRun.post;
import static testsupport.helpers.Api.importAndWait;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** local_models: the voices in built videos (volume, loudness, background music) and the project's emotions. */
final class LocalMixTests {
    private LocalMixTests() {}

    private static double level(String text, String name) {
        Matcher m = Text.search(name + ": (-?[0-9.]+) dB", text);
        check(m != null, "no " + name, text);
        return Double.parseDouble(m.group(1));
    }

    private static double meanDb(LocalRun run, String rid) {
        String out = Proc.run("ffmpeg", "-hide_banner", "-i", run.ctx.data.resolve(reel(rid).str("final")), "-af", "volumedetect", "-f", "null", "-").stderr();
        return level(out, "mean_volume");
    }

    /**
     * (2026-12-02) a built video has its scenes' voices mixed in: making one again marks it out of date (it used to stay
     * "built", so the finished video kept the old voice with nothing saying so)
     */
    static void builtVoice(LocalRun run) {
        String lp = run.project.str("id");
        J one = ok("/api/reels", J.obj("project_id", lp, "title", "Voice then build", "prompts", J.arr(J.obj("visual", "a sea", "maker", "site:kling"))));
        String oid = one.str("id"), video = "/api/reels/" + oid;
        String clip = video + "/clips/" + one.get("clips").get(0).str("id");
        ok(clip, J.obj("narration", "One two"));
        importAndWait(one, 0, run.ctx.tall);
        ok(video + "/build?wait=1");   // (this group has its own "built" further down)
        check(!reel(oid).truthy("final_stale"), reel(oid).opt("final_stale"));
        ok(clip + "/voice", J.obj());
        check(reel(oid).get("final_stale").isTrue());
        // (2026-12-02) the voice volume: 50–300 %, per video (else the project's); changing it marks the build out of date,
        // and the built voice is louder; "loudness" off or normal
        for (J bad : List.of(J.obj("voice_volume", 20), J.obj("voice_volume", 400), J.obj("voice_volume", "loud"), J.obj("loudness", "max")))
            eq(post(video, bad), 400, bad);
        ok(video, J.obj("audio", J.obj("clip_volume", 0)));   // only the voice, to measure it
        ok(video + "/build?wait=1");
        double quiet = meanDb(run, oid);
        ok(video, J.obj("voice_volume", 250));
        check(reel(oid).get("final_stale").isTrue());
        ok(video + "/build?wait=1");
        double loud = meanDb(run, oid);
        check(loud > quiet + 4, quiet, loud);
        ok("/api/projects", J.obj("id", lp, "voice_volume", 150, "loudness", "normal"));
        ok(video, J.obj("voice_volume", null));   // back to the project's
        ok(video + "/build?wait=1");
        ok("/api/projects", J.obj("id", lp, "voice_volume", null, "loudness", null));
        testsupport.helpers.Api.delete(video);
    }

    static void mix(LocalRun run) {
        String video = "/api/reels/" + run.rr, lp = run.project.str("id");
        // Build mixes each scene's voice in at its scene (the clip's own sound muted here, so only the voice is heard)
        ok(video, J.obj("audio", J.obj("clip_volume", 0, "tracks", J.arr())));
        J built = ok(video + "/build?wait=1", J.obj());
        String vd = Proc.run("ffmpeg", "-v", "info", "-i", run.ctx.data.resolve(built.str("final")), "-af", "volumedetect", "-f", "null", "-").stderr();
        check(level(vd, "max_volume") > -30, vd.substring(Math.max(0, vd.length() - 400)));   // the voice is in the finished video
        // background music: one track under the whole video, looped and quiet; checked, mixed in at Build, and taken away
        String bg = reel(run.rr).get("clips").get(0).get("voice").str("audio");
        for (Object bad : List.of(J.obj("id", "nope"), J.obj("id", bg, "volume", 150), J.obj("id", bg, "fade_in", 20), "loud"))
            eq(post(video, J.obj("background_music", bad)), 400, bad);
        ok(video, J.obj("background_music", J.obj("id", bg, "volume", 12, "fade_in", 1, "fade_out", 2)));
        eq(reel(run.rr).get("background_music").num("volume"), 12);
        ok(video + "/build?wait=1", J.obj());
        ok(video, J.obj("background_music", null));
        check(!reel(run.rr).has("background_music"));
        ok(video, J.obj("audio", null));
        // the project's own emotion table
        for (J bad : List.of(J.obj("emotions", J.obj("Bad Name", J.obj())), J.obj("emotions", J.obj("x", J.obj("speed", 5))), J.obj("emotions", "x"))) {
            J body = J.obj("id", lp);
            for (String k : bad.keys()) body.put(k, bad.get(k));
            eq(post("/api/projects", body), 400, bad);
        }
        ok("/api/projects", J.obj("id", lp, "emotions", J.obj("hopeful", J.obj("speed", 1.04, "pitch", 1, "pause", 0.3))));
        J pj = state().get("projects").byId(lp);
        check(pj.get("emotions").get("hopeful").is(J.obj("speed", 1.04, "pitch", 1.0, "volume", 0.0, "reverb", 0.0, "pause", 0.3))
                && state().get("voice_emotions").contains("excited"), pj.get("emotions"));
        ok(video, J.obj("voice_style", null));
        testsupport.helpers.Api.delete(video);
        testsupport.helpers.Api.delete("/api/projects/" + lp);
    }
}
