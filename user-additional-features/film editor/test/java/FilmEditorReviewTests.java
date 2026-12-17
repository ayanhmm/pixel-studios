package addontests.filmeditor;

import pixelstudios.web.addons.AudioChecks;
import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;

import java.util.List;
import java.util.Set;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;

/** Test group: film_editor_review (the voices and tracks; the picture on the frame is in FilmEditorFrameChecks). */
final class FilmEditorReviewTests {
    private FilmEditorReviewTests() {}

    static byte[] tone(TestContext ctx, String name, int f, double d) {
        return AudioChecks.toneBytes(ctx.tmp().resolve(name), "sine=f=" + f + ":duration=" + d);
    }

    private static JsonValue piece(String audio, String start, double offset) { return JsonValue.obj("audio", audio, "start", start, "offset", offset); }

    /** Upload a voice to Catalog → Audios and give its id. */
    private static String voice(TestContext ctx, String query, String file, int f, double d) {
        Http.Res a = Support.raw("/api/audio/upload?kind=voice&name=" + query, tone(ctx, file, f, d), file);
        check(a.status() == 200, a);
        return (a.json().truthy("audio") ? a.json().get("audio") : a.json()).str("id");
    }

    private static long uses(JsonValue doc, String audio) { return doc.get("items").filter(x -> x.get("src").opt("audio").is(audio)).size(); }

    private static boolean notInEdit(JsonValue d) { return d.get("notes").any(n -> n.str().contains("wasn't in your edit")); }

    private static List<JsonValue> scenes(JsonValue doc) { return doc.get("items").filter(x -> x.get("src").truthy("scene")); }

    /**
     * 2026-12-08 (owner's review of the film editor): every voice of the video in the editor (a scene's own voice and the
     * pieces after it, and ones added after the edit was made), never two pieces at once on a track, a piece placed,
     * sized, cropped and cut into a shape on the frame (checked in the export's pixels), 💾 saved versions (kept, newest
     * first, the Final video unchanged; deleted into Recently deleted and back), and a voice piece's words spoken.
     */
    static void filmEditorReview(TestContext ctx) {
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "TEST fe review", "topic", "t", "site", "kling", "format", "vertical"));
        JsonValue r = Api.newReel(p.str("id"), "TEST fe review v", List.of("a", "b"));
        String rid = r.str("id");
        try {
            for (int i : new int[] {0, 1}) Api.importAndWait(r, i, ctx.tall);
            String c0 = r.get("clips").get(0).str("id");
            String piece = voices(ctx, rid, c0);
            tracks(rid);
            FilmEditorFrameChecks.onTheFrame(ctx, rid, c0, piece);
        } finally {
            Http.call("DELETE", "/api/reels/" + rid);
            Http.call("DELETE", "/api/projects/" + p.str("id"));
        }
    }

    /** Every voice of the video is in the editor; gives the id of the second one. */
    private static String voices(TestContext ctx, String rid, String c0) {
        String editor = "/api/film-editor/reel/" + rid, more = "/api/reels/" + rid + "/clips/" + c0 + "/voice-more";
        Http.Res v = Support.raw("/api/reels/" + rid + "/clips/" + c0 + "/voice/upload", tone(ctx, "rv1.wav", 500, 1.5), "rv1.wav");
        check(v.status() == 200, v);
        String mainVoice = v.json().get("clip").get("voice").str("audio");
        String piece = voice(ctx, "Piece%20two", "rv2.wav", 700, 1.0);
        // a piece at the scene's start: it overlaps the scene's own voice, so it goes on a voice track of its own
        ok(more, JsonValue.obj("pieces", JsonValue.arr(piece(piece, "start", 0.3))));
        JsonValue d = Api.get(editor);
        List<JsonValue> voices = d.get("doc").get("items").filter(x -> x.get("src").truthy("audio"));
        check(Set.copyOf(voices.stream().map(x -> x.get("src").str("audio")).toList()).equals(Set.of(mainVoice, piece)), voices);
        check(voices.stream().map(x -> x.str("track")).distinct().count() == 2, voices);   // never two at once on one track
        java.util.Map<String, JsonValue> names = Support.by(d.get("doc").get("tracks"), "id");
        check(voices.stream().allMatch(x -> names.get(x.str("track")).str("name").contains("Voices")), voices, names);   // on voice tracks (not Sound effects)
        check(Support.set(d.get("voices"), "audio").equals(Set.of(mainVoice, piece)) && d.get("doc").get("voices_seen").size() == 2, d.get("voices"));
        // saved; then a voice piece added after: put in once, with a note
        ok(editor, JsonValue.obj("doc", d.get("doc")));
        Http.Res a3 = Support.raw("/api/audio/upload?kind=voice&name=Piece%20three", tone(ctx, "rv3.wav", 900, 0.6), "rv3.wav");
        String third = (a3.json().truthy("audio") ? a3.json().get("audio") : a3.json()).str("id");
        ok(more, JsonValue.obj("pieces", JsonValue.arr(piece(piece, "start", 0.3), piece(third, "after", 0.1))));
        JsonValue d2 = Api.get(editor);
        check(d2.get("doc").get("items").any(x -> x.get("src").opt("audio").is(third)) && notInEdit(d2), d2.get("notes"));
        JsonValue d3 = Api.get(editor);
        check(uses(d3.get("doc"), third) == 1 && !notInEdit(d3), d3.get("notes"));
        // a piece that starts after its scene ends (the voice before it is longer than the scene): listed in 🎙 Voices,
        // marked, not put on the timeline (Compile leaves it out); once it's inside the scene it's put in
        String fourth = voice(ctx, "Piece%20four", "rv4.wav", 800, 0.5);
        JsonValue first = piece(piece, "start", 0.3), second = piece(third, "after", 0.1);
        ok(more, JsonValue.obj("pieces", JsonValue.arr(first, second, piece(fourth, "after", 25))));
        JsonValue d5 = Api.get(editor);
        List<JsonValue> v4 = d5.get("voices").filter(x -> x.str("audio").equals(fourth));
        check(v4.size() == 1 && v4.get(0).opt("outside").is("after") && uses(d5.get("doc"), fourth) == 0, v4);
        ok(more, JsonValue.obj("pieces", JsonValue.arr(first, second, piece(fourth, "after", 0.1))));
        d3 = Api.get(editor);
        check(uses(d3.get("doc"), fourth) == 1 && !d3.get("voices").any(x -> x.truthy("outside")), d3.get("voices"));
        return piece;
    }

    /** Two pieces at once on one track (sent anyway): the later one goes on another track. */
    private static void tracks(String rid) {
        String editor = "/api/film-editor/reel/" + rid;
        JsonValue doc = Api.get(editor).get("doc");
        List<JsonValue> sc = scenes(doc);
        sc.get(1).put("at", Support.round3(sc.get(0).dbl("at") + 0.5));
        ok(editor, JsonValue.obj("doc", doc));
        JsonValue d4 = Api.get(editor);
        List<JsonValue> s4 = scenes(d4.get("doc"));
        JsonValue all = d4.get("doc").get("tracks");
        check(!s4.get(0).str("track").equals(s4.get(1).str("track")) && all.size() == doc.get("tracks").size(), all);   // onto the free track above (Overlay)
        JsonValue v2 = all.byId(s4.get(1).str("track"));
        check(v2.str("kind").equals("video") && all.strs("id").indexOf(v2.str("id")) < all.strs("id").indexOf(s4.get(0).str("track")), all);   // above it
        // with Overlay taken there too, a new video track is added above
        doc = d4.get("doc");
        List<JsonValue> s5 = scenes(doc);
        doc.get("items").add(s5.get(1).with("id", "it-third", "track", s5.get(0).str("track"), "at", Support.round3(s5.get(0).dbl("at") + 0.7)));
        ok(editor, JsonValue.obj("doc", doc));
        JsonValue after = Api.get(editor).get("doc");
        check(after.get("tracks").size() == doc.get("tracks").size() + 1 && after.get("tracks").strs("kind").subList(0, 3).equals(List.of("video", "video", "video")), after.get("tracks"));
        for (String t : after.get("tracks").strs("id")) {   // nothing at once on any track
            List<double[]> on = after.get("items").filter(x -> x.str("track").equals(t)).stream()
                    .map(x -> new double[] {x.dbl("at"), x.dbl("at") + x.dbl("len")}).sorted((a, b) -> Double.compare(a[0], b[0])).toList();
            boolean apart = true;
            for (int i = 1; i < on.size(); i++) apart &= on.get(i - 1)[1] <= on.get(i)[0] + 0.011;
            check(apart, t, on.stream().map(java.util.Arrays::toString).toList());
        }
        Api.delete(editor);   // back to as Compile joins it
    }
}
