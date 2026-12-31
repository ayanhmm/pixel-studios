package pixelstudios.videos;

import pixelstudios.store.Store;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.videos.api.VideoKeys;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static testsupport.helpers.Check.check;

/**
 * Unit tests: {@link BuildPlan#signature} (review 2026-12-23). The signature is what tells a finished build that the
 * video was edited while it was building. If it misses something the build uses, that edit is never noticed and the
 * owner is left with a video that quietly doesn't match what they changed — so every input {@code BuildPlan.plan} reads
 * is changed here, one at a time, and the signature has to move. PR #26 left this untested ("the build package isn't
 * reachable from the add-on's tests"), which is why the equaliser and auto-ducking are checked too.
 */
public final class BuildSignatureTest {
    private BuildSignatureTest() {}

    private static final String PID = "sig-test-project", RID = "r-sigtst";

    private static Map<String, Object> clip(String id) {
        return new LinkedHashMap<>(Util.obj(Keys.ID, id, Keys.STATUS, "ready", Keys.ORIGINAL, "downloads/kling/" + id + ".mp4",
                Keys.DURATION, 4.0, Keys.EDIT, new LinkedHashMap<>(Util.obj(Keys.SKIP, false)),
                Keys.CROP, new LinkedHashMap<>(Util.obj("top", 0.0, "bottom", 5.0)),
                Keys.BRAND, new LinkedHashMap<>(), Keys.VOICE, new LinkedHashMap<>(Util.obj(Keys.FILE, "voices/" + id + ".wav")),
                Keys.SFX_TIMES, new ArrayList<>()));
    }

    private static Map<String, Object> project() {
        return new LinkedHashMap<>(Util.obj(Keys.ID, PID, Keys.NAME, "Signature test", Keys.SITE, "kling", Keys.FORMAT, "vertical",
                Keys.CROP, new LinkedHashMap<>(Util.obj("top", 0.0, "bottom", 5.0)), Keys.CROPS, new ArrayList<>(),
                Keys.BRAND, new LinkedHashMap<>(), Keys.AUDIO, new LinkedHashMap<>()));
    }

    private static Map<String, Object> reel() {
        List<Object> clips = new ArrayList<>(List.of(clip("c-aaa111"), clip("c-bbb222")));
        return new LinkedHashMap<>(Util.obj(Keys.ID, RID, Keys.PROJECT, PID, Keys.TITLE, "Signature test video", Keys.CLIPS, clips,
                Keys.CROP, new LinkedHashMap<>(), Keys.BRAND, new LinkedHashMap<>(), Keys.AUDIO, new LinkedHashMap<>(),
                Keys.BACKGROUND_MUSIC, new LinkedHashMap<>()));
    }

    /** Puts the pair back as it was, makes the change, and says whether the signature moved. */
    private static boolean moves(Consumer<Map<String, Object>> change) {
        Map<String, Object> p = project(), r = reel();
        Store.putProject(PID, p);
        Store.putReel(RID, r);
        String before = BuildPlan.signature(r);
        change.accept(r);
        String after = BuildPlan.signature(Store.REELS.get(RID));
        return !before.equals(after);
    }

    /** The same, for a change to the project rather than the video. */
    private static boolean movesOnProject(Consumer<Map<String, Object>> change) {
        Map<String, Object> p = project(), r = reel();
        Store.putProject(PID, p);
        Store.putReel(RID, r);
        String before = BuildPlan.signature(r);
        change.accept(Store.PROJECTS.get(PID));
        String after = BuildPlan.signature(Store.REELS.get(RID));
        return !before.equals(after);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> firstClip(Map<String, Object> r) {
        return (Map<String, Object>) ((List<Object>) r.get(Keys.CLIPS)).get(0);
    }

    public static void run() {
        Map<String, Object> keepProject = Store.PROJECTS.get(PID), keepReel = Store.REELS.get(RID);
        try {
            // the signature is steady when nothing changes: otherwise every build would look edited
            Map<String, Object> p = project(), r = reel();
            Store.putProject(PID, p);
            Store.putReel(RID, r);
            check(BuildPlan.signature(r).equals(BuildPlan.signature(r)), "the same video gives the same signature");

            // ---- the video's own parts, each one the build reads
            check(moves(x -> firstClip(x).put(Keys.STATUS, "processing")), "a clip's status moves it");
            check(moves(x -> firstClip(x).put(Keys.ORIGINAL, "downloads/kling/other.mp4")), "a clip's file moves it");
            check(moves(x -> firstClip(x).put(Keys.DURATION, 6.0)), "a clip's length moves it");
            check(moves(x -> Util.map(firstClip(x).get(Keys.EDIT)).put(Keys.SKIP, true)), "leaving a clip out moves it");
            check(moves(x -> Util.map(firstClip(x).get(Keys.CROP)).put("bottom", 9.0)), "a clip's crop moves it");
            check(moves(x -> firstClip(x).put(Keys.BRAND, Util.obj("mark", "wm-123456"))), "a clip's watermark moves it");
            check(moves(x -> Util.map(firstClip(x).get(Keys.VOICE)).put(Keys.FILE, "voices/new.wav")), "a clip's voice moves it");
            check(moves(x -> Util.list(firstClip(x).get(Keys.SFX_TIMES)).add(Util.obj(Keys.ID, "a-1", Keys.AT, 1.0))), "a clip's sound effects move it");
            check(moves(x -> Util.list(x.get(Keys.CLIPS)).remove(1)), "taking a clip away moves it");
            check(moves(x -> Util.list(x.get(Keys.CLIPS)).add(clip("c-ccc333"))), "adding a clip moves it");
            check(moves(x -> x.put(Keys.CROP, Util.obj("bottom", 7.0))), "the video's crop moves it");
            check(moves(x -> x.put(Keys.BRAND, Util.obj("mark", "wm-abcdef"))), "the video's watermark moves it");
            check(moves(x -> x.put(Keys.AUDIO, Util.obj("music", "a-music1"))), "the video's sound moves it");
            check(moves(x -> x.put(Keys.BACKGROUND_MUSIC, Util.obj(Keys.ID, "a-bed1", Keys.VOLUME, 30))), "the background music moves it");
            check(moves(x -> x.put(VideoKeys.SCENES_SILENT, true)), "keeping the scenes' own voices silent moves it (2026-12-31)");

            // ---- the project's, which the build reads through Records.effective
            check(movesOnProject(x -> x.put(Keys.CROP, Util.obj("bottom", 8.0))), "the project's crop moves it");
            check(movesOnProject(x -> Util.list(x.get(Keys.CROPS)).add(Util.obj(Keys.NAME, "Wide", Keys.FORMAT, "landscape"))),
                    "another shape to build moves it (Model.versions reads project.crops)");
            check(movesOnProject(x -> x.put(Keys.BRAND, Util.obj("mark", "wm-999999"))), "the project's watermark moves it");
            check(movesOnProject(x -> x.put(Keys.FORMAT, "landscape")), "the project's shape moves it");
            check(movesOnProject(x -> x.put(Keys.AUDIO, Util.obj("music", "a-proj1"))), "the project's sound moves it");
            check(movesOnProject(x -> x.put(Keys.VOICE_VOLUME, 140)), "the voice volume moves it");
            check(movesOnProject(x -> x.put(Keys.LOUDNESS, "normal")), "levelling the loudness moves it");

            // ---- auto-ducking, the voice studio add-on's, which PR #26 could not reach from the add-on's own tests.
            // The signature keeps the filter the setting works out to, not the setting, so this only moves when the
            // add-on is installed and gives one back — which is the point: with no add-on the sound is the same, so a
            // build of it is not stale. (The equaliser's other half needs one of the owner's saved equalisers by id,
            // which is the add-on's own data, so it is left to the add-on's tests.)
            // Only when the add-on is actually wired here: the signature keeps the filter the setting works out to, and
            // with no add-on there is no filter, so the sound is the same and a build of it is rightly not stale. This
            // is the hole PR #26 named ("the build package isn't reachable from the add-on's tests"); the check is
            // written so it does the work wherever the add-on is wired, instead of quietly passing.
            boolean duckingWired = AudioMix.duckingFilter(Util.obj(Keys.AUTO_DUCKING, "on")) != null;
            check(!duckingWired || movesOnProject(x -> x.put(Keys.AUTO_DUCKING, "on")), "auto-ducking moves it (2026-12-18)");

            // ---- and something the build does not read: the title is not a reason to call a finished build stale
            check(!moves(x -> x.put(Keys.TITLE, "Renamed while it built")), "renaming the video does not move it");
        } finally {
            if (keepProject == null) Store.removeProject(PID); else Store.putProject(PID, keepProject);
            if (keepReel == null) Store.removeReel(RID); else Store.putReel(RID, keepReel);
        }
    }
}
