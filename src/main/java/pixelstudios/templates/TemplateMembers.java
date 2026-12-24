package pixelstudios.templates;

import pixelstudios.util.Keys;
import pixelstudios.store.Records;
import pixelstudios.util.Util;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Removing a character or thing wherever it is used. */
public final class TemplateMembers {
    // ---- (2026-12-08, owner: deleting a character or thing in Staging → Layers) nothing left pointing at one that's gone ----
    static final java.util.regex.Pattern MEMBER_REF = java.util.regex.Pattern.compile("(enter|in|exit|path|pathend|action|actionend|variant):(characters|things)\\.(\\d{1,2})(?:\\.(\\d{1,2}))?");

    /** How many characters a cast has (-1: as its layout says, not known here) and how many things (as the page counts them). */
    static int castCount(Map<String, Object> cast, String kind) {
        if (kind.equals("characters")) return cast != null && cast.get(Keys.CHARACTERS) instanceof List<?> l ? l.size() : -1;
        Map<String, Object> th = cast == null ? Map.of() : Util.map(cast.get(Keys.THINGS));
        return th.get(Keys.COUNT) instanceof Number n ? n.intValue() : th.get(Keys.MAX) instanceof Number n ? n.intValue() : 3;
    }

    /** A moment naming a character or thing the cast doesn't have (or an action it doesn't have). */
    static boolean pointsPast(Map<String, Object> cast, Object when) {
        java.util.regex.Matcher m = MEMBER_REF.matcher(String.valueOf(when));
        if (when == null || !m.matches()) return false;
        int n = Integer.parseInt(m.group(3)), count = castCount(cast, m.group(2));
        if (count >= 0 && n >= count) return true;
        if (!m.group(1).startsWith("action") || m.group(4) == null) return false;
        List<Map<String, Object>> members = m.group(2).equals("characters") ? (cast != null && cast.get(Keys.CHARACTERS) instanceof List ? Util.maps(cast.get(Keys.CHARACTERS)) : List.of()) : Util.maps(Util.map(cast == null ? null : cast.get(Keys.THINGS)).get(Keys.ITEMS));
        if (count < 0 && members.isEmpty()) return false;   // as its layout says, none set: nothing to check against
        List<Object> acts = n < members.size() ? Util.list(members.get(n).get(Keys.ACTIONS)) : List.of();
        return Integer.parseInt(m.group(4)) >= acts.size();
    }

    /** Each map of a list whose field names one that's gone starts at the scene's start instead (its seconds kept). How many. */
    static int unpoint(Map<String, Object> cast, Object list, String field) {
        int n = 0;
        if (!(list instanceof List)) return 0;
        for (Object o : Util.list(list)) if (o instanceof Map<?, ?> && pointsPast(cast, Util.map(o).get(field))) { Util.map(o).put(field, "start"); n++; }
        return n;
    }

    /** A template's or scene's own cast actions, sounds and camera: what names a missing one starts at the start. */
    public static int unpointAll(Map<String, Object> cast, Map<String, Object> ownCast, Object sfx, Map<String, Object> camera) {
        int n = 0;
        if (ownCast != null) {
            if (ownCast.get(Keys.CHARACTERS) instanceof List) for (Map<String, Object> c : Util.maps(ownCast.get(Keys.CHARACTERS))) n += unpoint(cast, MemberMoments.timed(c), "when");
            for (Map<String, Object> t : Util.maps(Util.map(ownCast.get(Keys.THINGS)).get(Keys.ITEMS))) n += unpoint(cast, MemberMoments.timed(t), "when");
        }
        n += unpoint(cast, sfx, "when");
        if (camera != null && pointsPast(cast, camera.get(Keys.WHEN))) { camera.put(Keys.WHEN, "start"); n++; }
        return n;
    }

    /** A scene after a save: its own actions, sounds, camera and voice pieces naming a character or thing its cast doesn't
     *  have start at the scene's start; its own pictures' layers, looks and variants of one that's gone are dropped. */
    public static void unpointScene(Map<String, Object> reel, Map<String, Object> clip) {
        Map<String, Object> video = Records.effective(Records.project(reel), reel);
        String tid = Util.truthy(clip, Keys.TEMPLATE) ? Util.str(clip, Keys.TEMPLATE) : Util.str(video, Keys.TEMPLATE);
        Map<String, Object> t = Templates.rawTemplate(tid);
        if (t == null) return;
        Map<String, Object> cast = clip.get(Keys.CAST) instanceof Map ? Util.map(clip.get(Keys.CAST)) : t.get(Keys.CAST) instanceof Map ? Util.map(t.get(Keys.CAST)) : null;
        Map<String, Object> ts = Util.map(clip.get(Keys.TEMPLATE_SETTINGS));
        unpointAll(cast, clip.get(Keys.CAST) instanceof Map ? Util.map(clip.get(Keys.CAST)) : null, clip.get(Keys.SFX), ts.get(Keys.CAMERA) instanceof Map ? Util.map(ts.get(Keys.CAMERA)) : null);
        unpoint(cast, clip.get(Keys.VOICE_MORE), "start");
        if (clip.get(Keys.IMAGES) instanceof Map) {
            Map<String, Object> im = Util.map(clip.get(Keys.IMAGES));
            for (String part : List.of("layers", "morphs", "variants")) if (im.get(part) instanceof Map) {
                Util.map(im.get(part)).keySet().removeIf((k) -> { String[] kk = k.split("\\."); if (kk.length != 2 || !kk[1].matches("\\d+")) return false; int c = castCount(cast, kk[0]); return c >= 0 && Integer.parseInt(kk[1]) >= c; });
                if (Util.map(im.get(part)).isEmpty()) im.remove(part);
            }
        }
    }

    /** A template as a scene uses it: its blocks with the scene's own, and the scene's own cast and SFX when it has them. */
    static Map<String, Object> forScene(Map<String, Object> t, Map<String, Object> clip) {
        Map<String, Object> o = new LinkedHashMap<>(TemplateNeeds.withOverrides(t, Util.map(clip.get(Keys.OVERRIDES))));
        if (clip.get(Keys.CAST) instanceof Map) o.put(Keys.CAST, clip.get(Keys.CAST));
        if (clip.get(Keys.SFX) instanceof List) o.put(Keys.SFX, clip.get(Keys.SFX));
        if (clip.get(Keys.ELEMENTS) instanceof List) o.put(Keys.ELEMENTS, clip.get(Keys.ELEMENTS));
        return o;
    }
}
