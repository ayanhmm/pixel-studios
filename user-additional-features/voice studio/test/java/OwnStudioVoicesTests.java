package addontests.voicestudio;

import pixelstudios.web.addons.AudioChecks;
import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.TempDirs;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;

/** Test group: voice_studio_own_voices. */
final class OwnStudioVoicesTests {
    private OwnStudioVoicesTests() {}

    private static final String VOICES = "/api/voice-studio/voices";

    private static Set<String> voiceIds() { return Support.set(Api.get(VOICES).get("voices"), "id"); }

    private static int post(JsonValue body) { return Support.status("POST", VOICES, body); }

    /**
     * 2026-12-08 (owner): the voice studio's own voices (named Voice and Clean settings, in the Voice tab's dropdown:
     * added, renamed, changed, deleted, checked like a voice card's effects) and lyrics on a voice not for a scene (kept
     * on the audio and its studio plan, each word timed; a scene's voice takes its words from the scene instead).
     */
    static void voiceStudioOwnVoices(TestContext ctx) {
        Path tmp = TempDirs.make("ps-vs8-");
        byte[] take = AudioChecks.toneBytes(tmp.resolve("a.wav"), "sine=frequency=220:duration=3", "-ar", "44100");
        Http.Res up = Support.raw("/api/voice-studio/piece", take, "take-1.wav");
        check(up.status() == 200, up);
        String a = up.json().str("id");
        Set<String> before = voiceIds();
        List<String> made = new ArrayList<>(), saved = new ArrayList<>();
        try {
            JsonValue d = ok(VOICES, JsonValue.obj("name", "TEST My narrator", "voice", JsonValue.obj("pitch", -2, "bass", 3, "echo", "room"), "clean", JsonValue.obj("denoise", "light", "normalize", true)));
            JsonValue v = d.get("voice");
            String id = v.str("id");
            made.add(id);
            check(id.startsWith("vv-") && v.get("voice").is(JsonValue.obj("pitch", -2, "bass", 3, "echo", "room")) && v.get("clean").is(JsonValue.obj("denoise", "light", "normalize", true)), v);
            check(Api.get(VOICES).get("voices").any(x -> x.str("id").equals(id)));
            // names: unique (any case), 1-40 characters; settings checked like a voice card's effects; only these fields
            check(post(JsonValue.obj("name", "test my NARRATOR")) == 409);
            check(post(JsonValue.obj("name", "")) == 400);
            check(post(JsonValue.obj("name", "x".repeat(41))) == 400);
            check(post(JsonValue.obj("name", "TEST bad", "voice", JsonValue.obj("pitch", 30))) == 400);
            check(post(JsonValue.obj("name", "TEST bad", "clean", JsonValue.obj("denoise", "max"))) == 400);
            check(post(JsonValue.obj("name", "TEST bad", "colour", "red")) == 400);
            // renamed: its settings stay; changed: its name stays
            JsonValue r1 = ok(VOICES, JsonValue.obj("id", id, "name", "TEST Deep narrator")).get("voice");
            check(r1.str("name").equals("TEST Deep narrator") && r1.get("voice").is(v.get("voice")) && r1.get("clean").is(v.get("clean")), r1);
            JsonValue r2 = ok(VOICES, JsonValue.obj("id", id, "voice", JsonValue.obj("pitch", -4), "clean", JsonValue.obj())).get("voice");
            check(r2.str("name").equals("TEST Deep narrator") && r2.get("voice").is(JsonValue.obj("pitch", -4)) && r2.get("clean").is(JsonValue.obj()), r2);
            check(post(JsonValue.obj("id", "vv-nothere", "name", "x")) == 404);
            // the settings work as a take's in a render
            check(ok("/api/voice-studio/render", JsonValue.obj("pieces", JsonValue.arr(JsonValue.obj("piece", a, "voice", r2.get("voice"), "clean", r2.get("clean"))))).dbl("duration") > 2);
            // lyrics: kept and timed on a voice saved to Catalog → Audios
            String lyr = "Hello there my friend\nthis is a song";
            JsonValue plan = JsonValue.obj("pieces", JsonValue.arr(JsonValue.obj("piece", a)));
            JsonValue sv = ok("/api/voice-studio/save", JsonValue.obj("plan", plan, "name", "TEST vs lyrics", "tags", JsonValue.arr(), "lyrics", lyr));
            JsonValue au = sv.get("audio");
            saved.add(au.str("id"));
            check(au.str("lyrics").equals(lyr) && au.get("words").strs("word").equals(List.of(lyr.split("\\s+"))), au.opt("words"));
            JsonValue words = au.get("words");
            check(words.all(w -> 0 <= w.dbl("start") && w.dbl("start") <= w.dbl("end") && w.dbl("end") <= 3.2) && words.get(-1).dbl("end") > words.get(0).dbl("start"), words);
            JsonValue kept = state().get("audio").byId(au.str("id"));
            check(kept.get("studio").str("lyrics").equals(lyr) && kept.str("lyrics").equals(lyr), kept.opt("studio"));
            check(Support.status("POST", "/api/voice-studio/save", JsonValue.obj("plan", plan, "name", "TEST vs long", "tags", JsonValue.arr(), "lyrics", "x".repeat(4001))) == 400);
            JsonValue plain = ok("/api/voice-studio/save", JsonValue.obj("plan", plan, "name", "TEST vs no lyrics", "tags", JsonValue.arr())).get("audio");
            saved.add(plain.str("id"));
            check(!plain.has("lyrics") && !plain.has("words"), plain);
            // deleted: gone from the list; what used its settings keeps them
            check(!Support.set(Api.delete(VOICES + "/" + id).get("voices"), "id").contains(id));
            made.remove(id);
            check(Support.status("DELETE", VOICES + "/" + id, null) == 404);
            check(voiceIds().equals(before));
        } finally {
            for (String i : made) Http.call("DELETE", VOICES + "/" + i);
            for (String i : saved) Http.call("DELETE", "/api/audio/" + i);
        }
    }
}
