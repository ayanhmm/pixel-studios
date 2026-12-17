package pixelstudios.web.connections;

import testsupport.helpers.JsonValue;
import testsupport.helpers.Programs;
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
        String out = Programs.run("ffmpeg", "-hide_banner", "-i", run.ctx.data.resolve(reel(rid).str("final")), "-af", "volumedetect", "-f", "null", "-").stderr();
        return level(out, "mean_volume");
    }

    /**
     * (2026-12-02) a built video has its scenes' voices mixed in: making one again marks it out of date (it used to stay
     * "built", so the finished video kept the old voice with nothing saying so)
     */
    static void builtVoice(LocalRun run) {
        String lp = run.project.str("id");
        JsonValue one = ok("/api/reels", JsonValue.obj("project_id", lp, "title", "Voice then build", "prompts", JsonValue.arr(JsonValue.obj("visual", "a sea", "maker", "site:kling"))));
        String oid = one.str("id"), video = "/api/reels/" + oid;
        String clip = video + "/clips/" + one.get("clips").get(0).str("id");
        ok(clip, JsonValue.obj("narration", "One two"));
        importAndWait(one, 0, run.ctx.tall);
        ok(video + "/build?wait=1");   // (this group has its own "built" further down)
        check(!reel(oid).truthy("final_stale"), reel(oid).opt("final_stale"));
        ok(clip + "/voice", JsonValue.obj());
        check(reel(oid).get("final_stale").isTrue());
        // (2026-12-02) the voice volume: 50–300 %, per video (else the project's); changing it marks the build out of date,
        // and the built voice is louder; "loudness" off or normal
        for (JsonValue bad : List.of(JsonValue.obj("voice_volume", 20), JsonValue.obj("voice_volume", 400), JsonValue.obj("voice_volume", "loud"), JsonValue.obj("loudness", "max")))
            eq(post(video, bad), 400, bad);
        ok(video, JsonValue.obj("audio", JsonValue.obj("clip_volume", 0)));   // only the voice, to measure it
        ok(video + "/build?wait=1");
        double quiet = meanDb(run, oid);
        ok(video, JsonValue.obj("voice_volume", 250));
        check(reel(oid).get("final_stale").isTrue());
        ok(video + "/build?wait=1");
        double loud = meanDb(run, oid);
        check(loud > quiet + 4, quiet, loud);
        ok("/api/projects", JsonValue.obj("id", lp, "voice_volume", 150, "loudness", "normal"));
        ok(video, JsonValue.obj("voice_volume", null));   // back to the project's
        ok(video + "/build?wait=1");
        ok("/api/projects", JsonValue.obj("id", lp, "voice_volume", null, "loudness", null));
        testsupport.helpers.Api.delete(video);
    }

    static void mix(LocalRun run) {
        String video = "/api/reels/" + run.rr, lp = run.project.str("id");
        // Build mixes each scene's voice in at its scene (the clip's own sound muted here, so only the voice is heard)
        ok(video, JsonValue.obj("audio", JsonValue.obj("clip_volume", 0, "tracks", JsonValue.arr())));
        JsonValue built = ok(video + "/build?wait=1", JsonValue.obj());
        String vd = Programs.run("ffmpeg", "-v", "info", "-i", run.ctx.data.resolve(built.str("final")), "-af", "volumedetect", "-f", "null", "-").stderr();
        check(level(vd, "max_volume") > -30, vd.substring(Math.max(0, vd.length() - 400)));   // the voice is in the finished video
        // background music: one track under the whole video, looped and quiet; checked, mixed in at Build, and taken away
        String bg = reel(run.rr).get("clips").get(0).get("voice").str("audio");
        for (Object bad : List.of(JsonValue.obj("id", "nope"), JsonValue.obj("id", bg, "volume", 150), JsonValue.obj("id", bg, "fade_in", 20), "loud"))
            eq(post(video, JsonValue.obj("background_music", bad)), 400, bad);
        ok(video, JsonValue.obj("background_music", JsonValue.obj("id", bg, "volume", 12, "fade_in", 1, "fade_out", 2)));
        eq(reel(run.rr).get("background_music").num("volume"), 12);
        ok(video + "/build?wait=1", JsonValue.obj());
        ok(video, JsonValue.obj("background_music", null));
        check(!reel(run.rr).has("background_music"));
        ok(video, JsonValue.obj("audio", null));
        // the project's own emotion table
        for (JsonValue bad : List.of(JsonValue.obj("emotions", JsonValue.obj("Bad Name", JsonValue.obj())), JsonValue.obj("emotions", JsonValue.obj("x", JsonValue.obj("speed", 5))), JsonValue.obj("emotions", "x"))) {
            JsonValue body = JsonValue.obj("id", lp);
            for (String k : bad.keys()) body.put(k, bad.get(k));
            eq(post("/api/projects", body), 400, bad);
        }
        ok("/api/projects", JsonValue.obj("id", lp, "emotions", JsonValue.obj("hopeful", JsonValue.obj("speed", 1.04, "pitch", 1, "pause", 0.3))));
        JsonValue pj = state().get("projects").byId(lp);
        check(pj.get("emotions").get("hopeful").is(JsonValue.obj("speed", 1.04, "pitch", 1.0, "volume", 0.0, "reverb", 0.0, "pause", 0.3))
                && state().get("voice_emotions").contains("excited"), pj.get("emotions"));
        ok(video, JsonValue.obj("voice_style", null));
        testsupport.helpers.Api.delete(video);
        testsupport.helpers.Api.delete("/api/projects/" + lp);
    }
}
