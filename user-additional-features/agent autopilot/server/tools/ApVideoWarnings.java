package pixelstudios.addons.autopilot.tools;

import pixelstudios.config.Config;
import pixelstudios.templates.api.TemplateKeys;
import pixelstudios.videos.api.VideoKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Auto-pilot: the warnings a video's ⚠ Warnings button shows, worked out on the server so the model can read them
 * (2026-12-12). Like the page's reelWarnings: a scene's pictures that are missing (a card with no picture and nothing
 * to generate it, or a file that's gone), pictures that aren't the video's or project's, scenes with no template, plus what
 * the page finds only when it draws: movements and poses that don't exist, background videos and sounds that aren't there.
 * (Overlaps are measured by the page as it draws, so they aren't here.)
 */
public final class ApVideoWarnings {
    private ApVideoWarnings() {}

    /** One warning: the scene's label, its kind, and what to do. */
    public record Warning(String scene, String kind, String text) {}

    /** A scene an online site makes that isn't downloaded yet: a note, not a reason to hold a build (the build fetches it). */
    static final String NOT_DOWNLOADED = "Not downloaded yet";
    /** A scene whose voice or video file is gone: Compile makes it again, so it's a note and never holds a build. */
    static final String MADE_AGAIN = "Made again", VOICE = "Voice";

    /** Whether a warning asks for a fix before building (not a note that Compile or a download takes care of). */
    public static boolean needsFix(Warning w) {
        return !w.kind().equals(NOT_DOWNLOADED) && !w.kind().equals(MADE_AGAIN) && !w.kind().equals(VOICE);
    }

    /** The video's warnings, or null when there's no such video. */
    public static List<Warning> of(String rid) throws IOException {
        Map<String, Object> st = U.map(ApTools.api("GET", null, "state").body());
        Map<String, Object> reel = null;
        for (Map<String, Object> r : U.maps(st.get(Keys.REELS))) if (U.str(r, Keys.ID).equals(rid)) reel = r;
        if (reel == null) return null;
        Map<String, Object> project = Map.of();
        for (Map<String, Object> p : U.maps(st.get(Keys.PROJECTS))) if (U.str(p, Keys.ID).equals(U.str(reel, Keys.PROJECT_ID))) project = p;
        Map<String, Map<String, Object>> cards = new LinkedHashMap<>(), byLibrary = new LinkedHashMap<>(), vcards = new LinkedHashMap<>();
        for (Map<String, Object> owner : List.of(project, reel)) {
            for (Map<String, Object> x : U.maps(owner.get(Keys.IMAGES))) { cards.put(U.str(x, Keys.ID), x); if (U.truthy(x, Keys.LIBRARY)) byLibrary.put(U.str(x, Keys.LIBRARY), x); }
            for (Map<String, Object> x : U.maps(owner.get(Keys.VIDEOS))) vcards.put(U.str(x, Keys.ID), x);
        }
        Set<String> images = ids(st.get(Keys.IMAGES)), audio = ids(st.get(Keys.AUDIO)), videos = ids(st.get(Keys.VIDEOS)), poses = ids(st.get(Keys.POSES));
        Set<String> movements = ids(st.get(Keys.MOVEMENTS)), templates = ids(U.map(st.get(Keys.TEMPLATES)).get(Keys.TEMPLATES));
        Map<String, Map<String, Object>> sites = new LinkedHashMap<>();
        for (Map<String, Object> x : U.maps(st.get(Keys.SITES))) sites.put(U.str(x, Keys.ID), x);
        List<Warning> out = new ArrayList<>();
        int i = 0;
        for (Map<String, Object> c : U.maps(reel.get(Keys.CLIPS))) {
            i++;
            if (U.truthy(U.map(c.get(Keys.EDIT)), Keys.SKIP)) continue;
            String label = "Scene " + i + (U.str(c, Keys.NAME).isBlank() ? "" : " (" + U.str(c, Keys.NAME) + ")") + " [" + U.str(c, Keys.ID) + "]";
            boolean ownVideo = U.truthy(c, Keys.FILE);
            // made at an online video site (like the page's clipMaker): its pictures go into the prompt, so only its file matters
            String mk = U.str(c, Keys.MAKER_EFFECTIVE).isBlank() ? "site" : U.str(c, Keys.MAKER_EFFECTIVE);
            Map<String, Object> site = sites.get(mk.startsWith("site:") ? mk.substring(5) : mk.equals("site") ? U.str(project, Keys.SITE) : "");
            if (site != null && !U.truthy(site, Keys.LOCAL)) {
                if (!ownVideo) out.add(new Warning(label, NOT_DOWNLOADED, "It's made on " + U.str(site, Keys.NAME) + " and isn't downloaded yet, so Compile leaves it out until it is."));
                continue;
            }
            String tpl = U.str(c, TemplateKeys.TEMPLATE_EFFECTIVE);
            if (tpl.isBlank()) { if (!ownVideo) out.add(new Warning(label, "Left out", "It has no template, so it can't be made and Compile leaves it out: give it one (change_scene template)."));
                continue; }
            if (!templates.isEmpty() && !templates.contains(tpl)) out.add(new Warning(label, "Left out", "Its template “" + tpl + "” doesn't exist: give it one of studio_resources' templates."));
            if (U.truthy(c, VideoKeys.VOICE_MISSING)) out.add(new Warning(label, VOICE, "Its voice recording is missing: Compile makes it again."));
            if (U.truthy(c, VideoKeys.FILE_MISSING)) out.add(new Warning(label, MADE_AGAIN, "Its video file is missing: Compile makes the scene again."));
            Map<String, Object> own = U.map(c.get(Keys.IMAGES));
            List<String> slots = new ArrayList<>();
            if (U.truthy(own, Keys.PLACE)) slots.add("place:" + U.str(own, Keys.PLACE));
            for (Object x : U.list(own.get(Keys.CHARACTERS))) slots.add("character:" + x);
            for (Object x : U.list(own.get(Keys.THINGS))) slots.add("thing:" + x);
            List<String> missing = new ArrayList<>(), empty = new ArrayList<>(), notOwn = new ArrayList<>(), gone = new ArrayList<>();
            for (String s : slots) {
                String kind = s.substring(0, s.indexOf(':')), id = s.substring(s.indexOf(':') + 1);
                if (id.isBlank() || id.equals("null")) continue;
                Map<String, Object> card = cards.get(id);
                if (card == null && byLibrary.containsKey(id)) continue;   // a Catalog picture one of their cards uses: shown
                if (card == null) { (images.contains(id) ? notOwn : missing).add(kind + " " + id); continue; }
                String nm = "“" + U.str(card, Keys.NAME) + "” (" + kind + " card " + id + ")";
                String file = U.str(card, Keys.IMAGE);
                if (!file.isBlank()) { if (!exists(file)) gone.add(nm); continue; }
                if (!(card.get(Keys.GEN) instanceof Map)) empty.add(nm);
            }
            if (!missing.isEmpty()) out.add(new Warning(label, "Missing pictures", String.join(", ", missing) + ": no such card or Catalog picture, so the scene is made without " + (missing.size() == 1 ? "it" : "them") + ". Use a card of the video or project (open_video lists them), or add one."));
            if (!empty.isEmpty()) out.add(new Warning(label, "Missing pictures", String.join(", ", empty) + (empty.size() == 1 ? " has" : " have") + " no picture and no Generate settings, so the scene is made without " + (empty.size() == 1 ? "it" : "them") + ". Give each a picture (search_catalog, then set_video_card with the Catalog picture) or Generate settings, or draw it."));
            if (!gone.isEmpty()) out.add(new Warning(label, "Missing pictures", String.join(", ", gone) + ": the picture's file is gone. Give " + (gone.size() == 1 ? "it" : "them") + " a picture again."));
            if (!notOwn.isEmpty()) out.add(new Warning(label, "Not this video's or project's", String.join(", ", notOwn) + (notOwn.size() == 1 ? " is a Catalog picture that isn't" : " are Catalog pictures that aren't") + " the video's or project's, so " + (notOwn.size() == 1 ? "it isn't" : "they aren't") + " shown. Add a card with that picture to the video, then name the card."));
            Set<String> badMoves = new java.util.LinkedHashSet<>(), badPoses = new java.util.LinkedHashSet<>();
            walkCast(c.get(Keys.CAST), movements, poses, badMoves, badPoses);
            if (!badMoves.isEmpty() && !movements.isEmpty()) out.add(new Warning(label, "Cast", "Movements that don't exist: " + String.join(", ", badMoves) + " (only the movements studio_resources lists go in moves)."));
            if (!badPoses.isEmpty() && !poses.isEmpty()) out.add(new Warning(label, "Cast", "Poses that don't exist: " + String.join(", ", badPoses) + "."));
            String bgv = U.str(U.map(c.get(Keys.BG)), Keys.VIDEO);
            if (!bgv.isBlank()) {
                Map<String, Object> vc = vcards.get(bgv);
                String cat = vc == null ? bgv : U.str(vc, Keys.VIDEO);
                if (vc == null && !videos.contains(bgv)) out.add(new Warning(label, "Background", "Its background video " + bgv + " doesn't exist."));
                else if (vc == null) out.add(new Warning(label, "Background", "Its background video " + bgv + " isn't one of the video's or project's video cards, so it isn't shown."));
                else if (!videos.contains(cat)) out.add(new Warning(label, "Background", "Its background video card “" + U.str(vc, Keys.NAME) + "” has no video in the Catalog."));
            }
            List<String> sounds = new ArrayList<>();
            for (Map<String, Object> x : U.maps(c.get(Keys.SFX))) if (U.truthy(x, Keys.AUDIO) && !audio.contains(U.str(x, Keys.AUDIO))) sounds.add(U.str(x, Keys.AUDIO));
            for (Map<String, Object> x : U.maps(c.get(Keys.VOICE_MORE))) if (U.truthy(x, Keys.AUDIO) && !audio.contains(U.str(x, Keys.AUDIO))) sounds.add(U.str(x, Keys.AUDIO));
            if (!sounds.isEmpty()) out.add(new Warning(label, "Sounds", "Sounds that aren't in Catalog → Audios: " + String.join(", ", sounds) + ", so they don't play."));
        }
        return out;
    }

    /** The warnings as text for a model ("No warnings." when there are none). Builds the studio's state once. */
    public static String text(String rid) {
        try { return text(rid, of(rid)); }
        catch (IOException | RuntimeException e) { return "The warnings couldn't be read: " + e.getMessage(); }
    }

    /** The same, for warnings already read (so a caller that needs both reads the state once). */
    public static String text(String rid, List<Warning> ws) {
        if (ws == null) return "No video " + rid + ". studio_overview lists them.";
        if (ws.isEmpty()) return "No warnings about video " + rid + ".";
        StringBuilder b = new StringBuilder(ws.size() + " warning(s) about video " + rid + " (the owner sees the same under ⚠ Warnings; fix missing pictures and scenes left out before building):\n");
        int n = 0;
        for (Warning w : ws) { if (n++ >= 40) { b.append("… and ").append(ws.size() - 40).append(" more\n"); break; } b.append("- ").append(w.scene()).append(" · ").append(w.kind()).append(": ").append(w.text()).append("\n"); }
        return b.toString();
    }

    /** How many warnings say a picture is missing or isn't shown (they'd make the video show less than it says). */
    public static long missing(List<Warning> ws) {
        return ws == null ? 0 : ws.stream().filter(w -> w.kind().equals("Missing pictures") || w.kind().equals("Not this video's or project's") || w.kind().equals("Left out")).count();
    }

    private static Set<String> ids(Object list) {
        Set<String> out = new HashSet<>();
        for (Map<String, Object> x : U.maps(list)) out.add(U.str(x, Keys.ID));
        return out;
    }

    /** Movement and pose ids anywhere in a cast (moves, move, pose), the ones that don't exist. */
    private static void walkCast(Object v, Set<String> movements, Set<String> poses, Set<String> badMoves, Set<String> badPoses) {
        if (v instanceof Map<?, ?> m) {
            for (Map.Entry<?, ?> e : m.entrySet()) {
                String k = String.valueOf(e.getKey());
                if (k.equals(Keys.MOVES) && e.getValue() instanceof List<?> l) { for (Object o : l) check(o instanceof Map<?, ?> mm ? mm.get(Keys.ID) : o, movements, badMoves); }
                else if (k.equals(Keys.MOVE) && e.getValue() instanceof String s) check(s, movements, badMoves);
                else if (k.equals(Keys.POSE) && e.getValue() instanceof String s) check(s, poses, badPoses);
                else walkCast(e.getValue(), movements, poses, badMoves, badPoses);
            }
        } else if (v instanceof List<?> l) for (Object o : l) walkCast(o, movements, poses, badMoves, badPoses);
    }

    private static void check(Object id, Set<String> known, Set<String> bad) {
        if (id instanceof String s && !s.isBlank() && !known.contains(s)) bad.add(s);
    }

    private static boolean exists(String userDataPath) {
        try { return Files.isRegularFile(Config.ud().resolve(userDataPath)); } catch (RuntimeException e) { return true; }
    }
}
