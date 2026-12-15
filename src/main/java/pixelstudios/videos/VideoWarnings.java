package pixelstudios.videos;

import pixelstudios.addons.AddOnData;
import pixelstudios.catalog.Cards;
import pixelstudios.catalog.Story;
import pixelstudios.config.Config;
import pixelstudios.store.Records;
import pixelstudios.store.SiteData;
import pixelstudios.templates.Templates;
import pixelstudios.util.Keys;
import pixelstudios.util.U;
import pixelstudios.videos.api.VideoKeys;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * (2026-12-15) A video's warnings that need no drawing: scenes left out, missing pictures, pictures that aren't the video's
 * own, a voice that is gone or out of date, a missing scene file, and (video level) no cover or covers. The page's Warnings
 * tab keeps the checks that need the scenes drawn (overlaps) and the wording is the page's own, so a line here reads the same
 * there. Each warning is {scene: its label ("Clip 2"), scene_id ("" for the whole video), kind, text, must_fix}; "Left out"
 * and "Missing pictures" are must_fix (the video would come out without something). build_makes: true marks one that a
 * build takes care of itself (a scene not downloaded yet, a made scene whose file is gone), so a build isn't held for it. Called under Store.LOCK.
 */
public final class VideoWarnings {
    private VideoWarnings() {}

    public static final String LEFT_OUT = "Left out", MISSING = "Missing pictures", NOT_OWN = "Not this video's or project's", VOICE = "Voice", CAMERA = "Camera", COVER = "Cover";
    /** The label of the warnings about the whole video. */
    public static final String WHOLE = "Whole video";

    private static Map<String, Object> warn(String label, String id, String kind, String text) {
        return U.obj("scene", label, "scene_id", id, Keys.KIND, kind, Keys.TEXT, text, "must_fix", kind.equals(LEFT_OUT) || kind.equals(MISSING));
    }

    /** (2026-12-15, PR #9 review #3) one that a build takes care of itself (it downloads the scene or makes it again): it never holds a build. */
    private static Map<String, Object> buildMakes(Map<String, Object> w) { w.put("build_makes", true); return w; }

    /** Every warning of the video: its scenes' (in order), then the whole video's. */
    public static List<Map<String, Object>> of(Map<String, Object> reel) {
        List<Map<String, Object>> out = new ArrayList<>();
        List<Map<String, Object>> clips = U.maps(reel.get(Keys.CLIPS));
        for (int i = 0; i < clips.size(); i++) scene(reel, clips.get(i), i, out);
        out.addAll(video(reel));
        return out;
    }

    /** The warnings about the whole video: no cover, no covers (only when an installed add-on keeps them). */
    public static List<Map<String, Object>> video(Map<String, Object> reel) {
        List<Map<String, Object>> out = new ArrayList<>();
        var fields = AddOnData.videoFields();
        if (fields.contains("cover") && U.map(reel.get("cover")).isEmpty())
            out.add(warn(WHOLE, "", COVER, "It has no cover (the design of its thumbnail): add one, so it has a thumbnail."));
        if (fields.contains("covers") && U.list(reel.get("covers")).isEmpty())
            out.add(warn(WHOLE, "", COVER, "It has no covers (one or two more designs of its thumbnail, e.g. for other sizes): add one or two."));
        return out;
    }

    private static boolean madeHere(Map<String, Object> reel, Map<String, Object> maker) {
        String m = U.str(maker, Keys.MAKER_EFFECTIVE);
        if (m.isEmpty()) m = "site";
        String id = m.startsWith("site:") ? m.substring(5) : m.equals("site") ? U.str(Records.project(reel), Keys.SITE) : "";
        Map<String, Object> s = id.isEmpty() ? null : SiteData.allSites().get(id);
        return s == null || U.truthy(s, Keys.LOCAL);
    }

    private static boolean hasFile(String file) {
        return !file.isBlank() && Files.isRegularFile(Config.ud().resolve(file));
    }

    static void scene(Map<String, Object> reel, Map<String, Object> clip, int i, List<Map<String, Object>> out) {
        if (U.truthy(U.map(clip.get(Keys.EDIT)), Keys.SKIP)) return;
        String label = U.truthy(clip, Keys.NAME) ? U.str(clip, Keys.NAME) : "Clip " + (i + 1), id = U.str(clip, Keys.ID);
        Map<String, Object> c = Model.clipOut(reel, clip);
        if (!madeHere(reel, c)) {
            if (!U.truthy(clip, Keys.ORIGINAL)) {
                Map<String, Object> s = SiteData.allSites().get(U.str(Records.project(reel), Keys.SITE));
                out.add(buildMakes(warn(label, id, LEFT_OUT, "It's made on " + (s == null ? "a video site" : U.str(s, Keys.NAME)) + " and isn't downloaded yet, so Compile leaves it out.")));
            }
            return;
        }
        String tpl = U.str(c, "template_effective");
        Map<String, Object> t = tpl.isEmpty() ? null : Templates.template(tpl);
        if (t == null) { out.add(warn(label, id, LEFT_OUT, "It has no template, so it can't be made" + (U.truthy(clip, Keys.ORIGINAL) ? ": Compile uses its last video" : ", so Compile leaves it out") + ".")); return; }
        if (U.truthy(c, VideoKeys.CAMERA_NOTE)) out.add(warn(label, id, CAMERA, U.str(c, VideoKeys.CAMERA_NOTE)));
        if (U.truthy(c, VideoKeys.VOICE_MISSING)) out.add(warn(label, id, VOICE, "Its voice recording is missing (moved to Recently deleted, or its file is gone): Compile makes it again (a build stops until it's there)."));
        if (U.truthy(c, VideoKeys.FILE_MISSING)) out.add(U.truthy(clip, Keys.RENDERED) ? buildMakes(warn(label, id, LEFT_OUT, "Its made video is missing: Compile makes the scene again."))
                : warn(label, id, LEFT_OUT, "Its video file is missing: download or add it again (📎), or it's left out."));
        if (U.truthy(c, Keys.VOICE) && U.truthy(c, VideoKeys.VOICE_STALE) && !U.truthy(c, Keys.VOICE_REMAKE))
            out.add(warn(label, id, VOICE, "Its words changed since its voice was made, and the voice isn't marked Needs remake, so Compile keeps the old voice. Tick Needs remake in its Voice tab to make it again."));
        pictures(reel, clip, t, label, id, out);
    }

    /** A card's name when its picture is missing (no file, and not one that is generated at Compile), else null. */
    private static String noPicture(Map<String, Object> reel, String pic) {
        Map<String, Object> card = Story.item(reel, pic);
        if (card != null) return U.truthy(card, Keys.GEN) || hasFile(U.str(card, Keys.IMAGE)) ? null : U.str(card, Keys.NAME);
        Map<String, Object> p = Cards.picture(reel, pic);   // a Catalog picture one of its cards uses
        return p == null || hasFile(U.str(p, Keys.FILE)) ? null : U.str(p, Keys.NAME);
    }

    private static void pictures(Map<String, Object> reel, Map<String, Object> clip, Map<String, Object> tpl, String label, String id, List<Map<String, Object>> out) {
        Map<String, Object> own = U.map(clip.get(Keys.IMAGES));
        List<String> slots = new ArrayList<>(), missing = new ArrayList<>();
        if (U.truthy(own, Keys.PLACE)) slots.add(U.str(own, Keys.PLACE));
        for (String k : List.of("characters", "things")) for (Object o : U.list(own.get(k))) slots.add(String.valueOf(o));
        long notOwn = slots.stream().filter(p -> !p.isBlank() && !Cards.ownPicture(reel, p)).count();
        long need = U.map(tpl.get(Keys.NEEDS)).get(Keys.CHARACTERS) instanceof Number n ? n.longValue() : 0;
        boolean sameBg = U.truthy(U.map(clip.get(Keys.BG)), Keys.SAME), bgVideo = U.truthy(U.map(clip.get(Keys.BG)), Keys.VIDEO);
        List<String> chars = new ArrayList<>(), places = new ArrayList<>();   // the pictures it would show: its own, else the story's
        for (Object o : U.list(own.get(Keys.CHARACTERS))) chars.add(String.valueOf(o));
        if (U.truthy(own, Keys.PLACE)) places.add(U.str(own, Keys.PLACE));
        for (Object o : U.list(clip.get(Keys.IMAGE_REFS))) {
            Map<String, Object> x = Story.item(reel, String.valueOf(o));
            if (x == null) continue;
            if (U.str(x, Keys.KIND).equals("character") && U.list(own.get(Keys.CHARACTERS)).isEmpty()) chars.add(U.str(x, Keys.ID));
            if (U.str(x, Keys.KIND).equals("place") && !U.truthy(own, Keys.PLACE) && !sameBg) places.add(U.str(x, Keys.ID));
        }
        boolean ownPlaceOk = !U.truthy(own, Keys.PLACE) || Cards.ownPicture(reel, U.str(own, Keys.PLACE));   // one that isn't the video's: not shown, said below
        if (!bgVideo && !sameBg && ownPlaceOk && !places.isEmpty()) {
            String first = null;
            boolean any = false;
            for (String p : places) { String m = noPicture(reel, p); if (m == null) any = true; else if (first == null) first = m; }
            if (!any) missing.add("a picture of " + first);
        }
        int k = 0;
        for (String p : chars) {
            if (k++ >= need) break;
            if (!Cards.ownPicture(reel, p)) continue;   // not shown at all: said under "not this video's"
            String m = noPicture(reel, p);
            if (m != null) missing.add("a picture of " + m);
        }
        if (!missing.isEmpty()) out.add(warn(label, id, MISSING, String.join(", ", missing) + (missing.size() == 1 ? " is" : " are") + " missing, so it's made without " + (missing.size() == 1 ? "it" : "them") + "."));
        if (notOwn > 0) out.add(warn(label, id, NOT_OWN, notOwn + " of its pictures " + (notOwn == 1 ? "isn't" : "aren't") + " this video's or project's, so " + (notOwn == 1 ? "it isn't" : "they aren't") + " shown. Add " + (notOwn == 1 ? "it" : "them") + " to the video's Images."));
    }
}
