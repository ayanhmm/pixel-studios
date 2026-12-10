package pixelstudios;

import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Removing a character or thing wherever it is used. */
final class TemplateMembers {
    // ---- (2026-12-08, Ayan: deleting a character or thing in Staging → Layers) nothing left pointing at one that's gone ----
    static final java.util.regex.Pattern MEMBER_REF = java.util.regex.Pattern.compile("(enter|in|exit|path|pathend|action|actionend|variant):(characters|things)\\.(\\d{1,2})(?:\\.(\\d{1,2}))?");

    /** How many characters a cast has (-1: as its layout says, not known here) and how many things (as the page counts them). */
    static int castCount(Map<String, Object> cast, String kind) {
        if (kind.equals("characters")) return cast != null && cast.get("characters") instanceof List<?> l ? l.size() : -1;
        Map<String, Object> th = cast == null ? Map.of() : U.map(cast.get("things"));
        return th.get("count") instanceof Number n ? n.intValue() : th.get("max") instanceof Number n ? n.intValue() : 3;
    }

    /** A moment naming a character or thing the cast doesn't have (or an action it doesn't have). */
    static boolean pointsPast(Map<String, Object> cast, Object when) {
        java.util.regex.Matcher m = MEMBER_REF.matcher(String.valueOf(when));
        if (when == null || !m.matches()) return false;
        int n = Integer.parseInt(m.group(3)), count = castCount(cast, m.group(2));
        if (count >= 0 && n >= count) return true;
        if (!m.group(1).startsWith("action") || m.group(4) == null) return false;
        List<Map<String, Object>> members = m.group(2).equals("characters") ? (cast != null && cast.get("characters") instanceof List ? U.maps(cast.get("characters")) : List.of()) : U.maps(U.map(cast == null ? null : cast.get("things")).get("items"));
        if (count < 0 && members.isEmpty()) return false;   // as its layout says, none set: nothing to check against
        List<Object> acts = n < members.size() ? U.list(members.get(n).get("actions")) : List.of();
        return Integer.parseInt(m.group(4)) >= acts.size();
    }

    /** Each map of a list whose field names one that's gone starts at the scene's start instead (its seconds kept). How many. */
    static int unpoint(Map<String, Object> cast, Object list, String field) {
        int n = 0;
        if (!(list instanceof List)) return 0;
        for (Object o : U.list(list)) if (o instanceof Map<?, ?> && pointsPast(cast, U.map(o).get(field))) { U.map(o).put(field, "start"); n++; }
        return n;
    }

    /** A template's or scene's own cast actions, sounds and camera: what names a missing one starts at the start. */
    static int unpointAll(Map<String, Object> cast, Map<String, Object> ownCast, Object sfx, Map<String, Object> camera) {
        int n = 0;
        if (ownCast != null) {
            if (ownCast.get("characters") instanceof List) for (Map<String, Object> c : U.maps(ownCast.get("characters"))) n += unpoint(cast, c.get("actions"), "when");
            for (Map<String, Object> t : U.maps(U.map(ownCast.get("things")).get("items"))) n += unpoint(cast, t.get("actions"), "when");
        }
        n += unpoint(cast, sfx, "when");
        if (camera != null && pointsPast(cast, camera.get("when"))) { camera.put("when", "start"); n++; }
        return n;
    }

    /** A scene after a save: its own actions, sounds, camera and voice pieces naming a character or thing its cast doesn't
     *  have start at the scene's start; its own pictures' layers, looks and variants of one that's gone are dropped. */
    static void unpointScene(Map<String, Object> reel, Map<String, Object> clip) {
        Map<String, Object> video = Scenes.effective(Model.project(reel), reel);
        String tid = U.truthy(clip, "template") ? U.str(clip, "template") : U.str(video, "template");
        Map<String, Object> t = Templates.rawTemplate(tid);
        if (t == null) return;
        Map<String, Object> cast = clip.get("cast") instanceof Map ? U.map(clip.get("cast")) : t.get("cast") instanceof Map ? U.map(t.get("cast")) : null;
        Map<String, Object> ts = U.map(clip.get("template_settings"));
        unpointAll(cast, clip.get("cast") instanceof Map ? U.map(clip.get("cast")) : null, clip.get("sfx"), ts.get("camera") instanceof Map ? U.map(ts.get("camera")) : null);
        unpoint(cast, clip.get("voice_more"), "start");
        if (clip.get("images") instanceof Map) {
            Map<String, Object> im = U.map(clip.get("images"));
            for (String part : List.of("layers", "morphs", "variants")) if (im.get(part) instanceof Map) {
                U.map(im.get(part)).keySet().removeIf((k) -> { String[] kk = k.split("\\."); if (kk.length != 2 || !kk[1].matches("\\d+")) return false; int c = castCount(cast, kk[0]); return c >= 0 && Integer.parseInt(kk[1]) >= c; });
                if (U.map(im.get(part)).isEmpty()) im.remove(part);
            }
        }
    }

    /** A template as a scene uses it: its blocks with the scene's own, and the scene's own cast and SFX when it has them. */
    static Map<String, Object> forScene(Map<String, Object> t, Map<String, Object> clip) {
        Map<String, Object> o = new LinkedHashMap<>(TemplateNeeds.withOverrides(t, U.map(clip.get("overrides"))));
        if (clip.get("cast") instanceof Map) o.put("cast", clip.get("cast"));
        if (clip.get("sfx") instanceof List) o.put("sfx", clip.get("sfx"));
        if (clip.get("elements") instanceof List) o.put("elements", clip.get("elements"));
        return o;
    }
}
