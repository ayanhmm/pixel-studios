package addontests.filmeditor.unit;

import pixelstudios.addons.filmeditor.validation.FilmDocumentCheck;
import pixelstudios.addons.filmeditor.validation.FilmPlaceCheck;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: checking an edit list and a piece's place on the frame. */
public final class FilmValidationTest {
    private FilmValidationTest() {}

    private static Map<String, Object> doc(Object... tracks) { return Util.obj("name", "x", "w", 1080L, "h", 1920L, "tracks", List.of(tracks), "items", List.of()); }

    public static void run() {
        Map<String, Object> video = Util.obj("id", "v1", "kind", "video", "name", "Video");
        eq(FilmDocumentCheck.error(Util.obj(), "fp-000000", false), "Send the edit list as doc.");
        eq(FilmDocumentCheck.error(doc(video), "fp-000000", false), null);
        eq(FilmDocumentCheck.error(doc(), "fp-000000", false), "It has 1 to 24 tracks.");
        eq(FilmDocumentCheck.error(doc(video, video), "fp-000000", false), "Each track has its own id (a-z, 0-9, -).");
        Map<String, Object> small = doc(video);
        small.put("w", 10L);
        eq(FilmDocumentCheck.error(small, "fp-000000", false), "Its size is w × h, 64 to 3840 pixels.");
        eq(FilmDocumentCheck.error(small, "video-x", true), null, "a studio video's edit has the video's size");

        Map<String, Object> sent = doc(Util.obj("id", "v1", "kind", "video", "name", "Video", "volume", 100L, "mute", false));
        sent.put("changed", "now");
        Map<String, Object> kept = FilmDocumentCheck.clean(sent);
        check(!kept.containsKey("changed"), "what the page adds for itself is dropped");
        eq(Util.maps(kept.get("tracks")).get(0), Util.obj("id", "v1", "kind", "video", "name", "Video"));

        eq(FilmPlaceCheck.placeError(Util.obj(), "audio"), null);
        eq(FilmPlaceCheck.placeError(Util.obj("shape", "star"), "audio"), "only a piece on a video track has a place, crop or shape");
        eq(FilmPlaceCheck.placeError(Util.obj("shape", "blob"), "video"), "its shape is rect, rounded, circle, heart, star, diamond");
        eq(FilmPlaceCheck.placeError(Util.obj("crop", Util.obj("l", 0.5, "r", 0.5)), "video"), "its crop leaves at least 5% of it");
    }
}
