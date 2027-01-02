package pixelstudios.videos;

import pixelstudios.addons.AddOnData;
import pixelstudios.catalog.Cards;
import pixelstudios.catalog.Deliveries;
import pixelstudios.catalog.ImageWarnings;
import pixelstudios.catalog.WarningList;
import pixelstudios.catalog.Story;
import pixelstudios.config.Config;
import pixelstudios.store.Records;
import pixelstudios.store.SiteData;
import pixelstudios.templates.Templates;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.videos.api.VideoKeys;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * (2026-12-15) A video's warnings that need no drawing: scenes left out, missing pictures, pictures that aren't the video's
 * own, a voice that is gone or out of date, a missing scene file, and (video level) no cover or covers. (2027-01-01) Their
 * names, words and must-fix are in configs/lists/warnings/ (catalog.WarningList); the plain ones are rules there over the
 * scene's facts (see {@link #facts}), the rest are worked out here by their id. The page shows these and keeps only the checks
 * that need the scenes drawn (overlaps, words, framing), so each warning is said once. Each warning is {scene: its label ("Clip 2"), scene_id ("" for the whole video), kind, text, must_fix}; "Left out"
 * and "Missing pictures" are must_fix (the video would come out without something). build_makes: true marks one that a
 * build takes care of itself (a scene not downloaded yet, a made scene whose file is gone), so a build isn't held for it. Called under Store.LOCK.
 */
public final class VideoWarnings {
    private VideoWarnings() {}

    /** The label of the warnings about the whole video. */
    public static final String WHOLE = "Whole video";

    /** One warning of the list (WarningList), for a scene (label, id) or the whole video. vars: name, value, … */
    private static Map<String, Object> warn(String label, String id, String alert, String form, Object... vars) {
        Map<String, Object> w = Util.obj("scene", label, "scene_id", id);
        w.putAll(WarningList.warn(alert, form, vars));
        return w;
    }

    /** (2026-12-15, PR #9 review #3) one that a build takes care of itself (it downloads the scene or makes it again): it never holds a build. */
    private static Map<String, Object> buildMakes(Map<String, Object> w) { w.put("build_makes", true); return w; }

    /** Every warning of the video: its scenes' (in order), then the whole video's. */
    public static List<Map<String, Object>> of(Map<String, Object> reel) {
        List<Map<String, Object>> out = new ArrayList<>();
        List<Map<String, Object>> clips = Util.maps(reel.get(Keys.CLIPS));
        for (int i = 0; i < clips.size(); i++) scene(reel, clips.get(i), i, out);
        out.addAll(video(reel));
        return out;
    }

    /** The warnings about the whole video: no cover, no covers (only when an installed add-on keeps them). */
    public static List<Map<String, Object>> video(Map<String, Object> reel) {
        List<Map<String, Object>> out = new ArrayList<>();
        var fields = AddOnData.videoFields();
        if (fields.contains("cover") && Util.map(reel.get("cover")).isEmpty())
            out.add(warn(WHOLE, "", "cover-none", ""));
        if (fields.contains("covers") && Util.list(reel.get("covers")).isEmpty())
            out.add(warn(WHOLE, "", "covers-none", ""));
        return out;
    }

    private static boolean madeHere(Map<String, Object> reel, Map<String, Object> maker) {
        String m = Util.str(maker, Keys.MAKER_EFFECTIVE);
        if (m.isEmpty()) m = "site";
        String id = m.startsWith("site:") ? m.substring(5) : m.equals("site") ? Util.str(Records.project(reel), Keys.SITE) : "";
        Map<String, Object> s = id.isEmpty() ? null : SiteData.allSites().get(id);
        return s == null || Util.truthy(s, Keys.LOCAL);
    }

    private static boolean hasFile(String file) {
        return !file.isBlank() && Files.isRegularFile(Config.ud().resolve(file));
    }

    /** (2026-12-29) An expressive scene that names a dialogue delivery that isn't there: its words would be spoken as neutral. */
    private static void delivery(Map<String, Object> reel, Map<String, Object> clip, String label, String id, List<Map<String, Object>> out) {
        Map<String, Object> project = Records.project(reel);
        if (!Util.str(Records.effective(project, reel), Keys.VOICE_STYLE).equals("expressive")) return;
        Map<String, Object> table = Deliveries.resolved(project, reel, clip);
        for (String n : Deliveries.pickedBy(clip)) if (!table.containsKey(Deliveries.readAs(table, n)))
            out.add(warn(label, id, "dialogue-delivery", "", "delivery", n));
    }

    static void scene(Map<String, Object> reel, Map<String, Object> clip, int i, List<Map<String, Object>> out) {
        if (Util.truthy(Util.map(clip.get(Keys.EDIT)), Keys.SKIP)) return;
        String label = Util.truthy(clip, Keys.NAME) ? Util.str(clip, Keys.NAME) : "Clip " + (i + 1), id = Util.str(clip, Keys.ID);
        Map<String, Object> c = Model.clipOut(reel, clip);
        boolean heard = !AudioMix.scenesSilent(reel);   // (2026-12-31) a video whose scenes keep silent has nothing to say about their voices
        if (heard) delivery(reel, clip, label, id, out);
        if (!madeHere(reel, c)) {
            if (!Util.truthy(clip, Keys.ORIGINAL)) {
                Map<String, Object> s = SiteData.allSites().get(Util.str(Records.project(reel), Keys.SITE));
                out.add(buildMakes(warn(label, id, "left-out-site", "", "site", s == null ? "a video site" : Util.str(s, Keys.NAME))));
            }
            return;
        }
        String tpl = Util.str(c, "template_effective");
        Map<String, Object> t = tpl.isEmpty() ? null : Templates.template(tpl);
        if (t == null) { out.add(warn(label, id, "left-out-no-template", Util.truthy(clip, Keys.ORIGINAL) ? "kept" : "left_out")); return; }
        Map<String, Object> facts = facts(reel, clip, c);
        for (String alert : WarningList.holding("scene", facts)) {   // camera, voice missing, a missing file, a voice out of date: rules in the list
            Map<String, Object> w = warn(label, id, alert, "", facts.entrySet().stream().flatMap(e -> java.util.stream.Stream.of(e.getKey(), e.getValue())).toArray());
            out.add(alert.equals("left-out-made-missing") ? buildMakes(w) : w);
        }
        pictures(reel, clip, t, label, id, out);
        DraggingScenes.Drag drag = DraggingScenes.of(reel, clip, c);   // (2027-01-02) nothing new happens for a while after its words
        if (drag != null) { Map<String, Object> w = Util.obj("scene", label, "scene_id", id); w.putAll(DraggingScenes.warning(drag)); out.add(w); }
    }

    /** (2027-01-01) What the list's rules may ask of a scene (the facts in configs/lists/warnings/). c: Model.clipOut. */
    public static Map<String, Object> facts(Map<String, Object> reel, Map<String, Object> clip, Map<String, Object> c) {
        Map<String, Object> f = new java.util.LinkedHashMap<>();
        f.put("scenes_silent", AudioMix.scenesSilent(reel));
        if (Util.truthy(c, VideoKeys.CAMERA_NOTE)) f.put("camera_note", Util.str(c, VideoKeys.CAMERA_NOTE));
        f.put("voice_missing", Util.truthy(c, VideoKeys.VOICE_MISSING));
        f.put("has_voice", Util.truthy(c, Keys.VOICE));
        f.put("voice_stale", Util.truthy(c, VideoKeys.VOICE_STALE));
        f.put("voice_remake", Util.truthy(c, Keys.VOICE_REMAKE));
        f.put("file_missing", Util.truthy(c, VideoKeys.FILE_MISSING));
        f.put("rendered", Util.truthy(clip, Keys.RENDERED));
        return f;
    }

    /** A card's name when its picture is missing (no file, and not one that is generated at Compile), else null. */
    private static String noPicture(Map<String, Object> reel, String pic) {
        Map<String, Object> card = Story.item(reel, pic);
        if (card != null) return Util.truthy(card, Keys.GEN) || hasFile(Util.str(card, Keys.IMAGE)) ? null : Util.str(card, Keys.NAME);
        Map<String, Object> p = Cards.picture(reel, pic);   // a Catalog picture one of its cards uses
        return p == null || hasFile(Util.str(p, Keys.FILE)) ? null : Util.str(p, Keys.NAME);
    }

    private static void pictures(Map<String, Object> reel, Map<String, Object> clip, Map<String, Object> tpl, String label, String id, List<Map<String, Object>> out) {
        Map<String, Object> own = Util.map(clip.get(Keys.IMAGES));
        List<String> slots = new ArrayList<>(), missing = new ArrayList<>();
        if (Util.truthy(own, Keys.PLACE)) slots.add(Util.str(own, Keys.PLACE));
        for (String k : List.of("characters", "things")) for (Object o : Util.list(own.get(k))) slots.add(String.valueOf(o));
        long notOwn = slots.stream().filter(p -> !p.isBlank() && !Cards.ownPicture(reel, p)).count();
        long need = Util.map(tpl.get(Keys.NEEDS)).get(Keys.CHARACTERS) instanceof Number n ? n.longValue() : 0;
        boolean sameBg = Util.truthy(Util.map(clip.get(Keys.BG)), Keys.SAME), bgVideo = Util.truthy(Util.map(clip.get(Keys.BG)), Keys.VIDEO);
        List<String> chars = new ArrayList<>(), places = new ArrayList<>();   // the pictures it would show: its own, else the story's
        for (Object o : Util.list(own.get(Keys.CHARACTERS))) chars.add(String.valueOf(o));
        if (Util.truthy(own, Keys.PLACE)) places.add(Util.str(own, Keys.PLACE));
        for (Object o : Util.list(clip.get(Keys.IMAGE_REFS))) {
            Map<String, Object> x = Story.item(reel, String.valueOf(o));
            if (x == null) continue;
            if (Util.str(x, Keys.KIND).equals("character") && Util.list(own.get(Keys.CHARACTERS)).isEmpty()) chars.add(Util.str(x, Keys.ID));
            if (Util.str(x, Keys.KIND).equals("place") && !Util.truthy(own, Keys.PLACE) && !sameBg) places.add(Util.str(x, Keys.ID));
        }
        boolean ownPlaceOk = !Util.truthy(own, Keys.PLACE) || Cards.ownPicture(reel, Util.str(own, Keys.PLACE));   // one that isn't the video's: not shown, said below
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
        k = 0;
        for (String p : chars) {   // (2026-12-18) the pictures' own warnings (a rigged character with no eyes…), for the characters it shows
            if (k++ >= need) break;
            Map<String, Object> pic = Cards.picture(reel, p);
            for (Map<String, Object> w : ImageWarnings.ofScenePicture(reel, p))
                if (!List.of("Missing file", ImageWarnings.VARIANT_PARTS).contains(Util.str(w, Keys.KIND))) out.add(warn(label, id, "picture-warning", "", "picture", Util.str(pic, Keys.NAME), "text", Util.str(w, Keys.TEXT)));
        }
        for (Map<String, Object> m : VariantMovementWarnings.of(reel, clip, tpl)) { Map<String, Object> w = Util.obj("scene", label, "scene_id", id); w.putAll(m); out.add(w); }   // (2026-12-29) a movement the shown variant has no part for
        if (!missing.isEmpty()) out.add(warn(label, id, "missing-pictures", missing.size() == 1 ? "one" : "many", "list", String.join(", ", missing)));
        if (notOwn > 0) out.add(warn(label, id, "not-own-pictures", notOwn == 1 ? "one" : "many", "count", notOwn));
    }
}
