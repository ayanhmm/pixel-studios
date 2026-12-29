package pixelstudios.catalog;

import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.store.Store;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * (2026-12-28) What a word search of pictures and sounds reads of each one: the same words the Library's Images and
 * Audio pages search through ({@code imgSearchText} and {@code audSearchText} in {@code static/js/catalog/}), so the
 * studio's paged search ({@link pixelstudios.catalog.api.MediaFindService}) and the page find the same things. The
 * answer is in lower case.
 *
 * <p>Pictures: name, description, other names (aliases), where it came from, credit, who made it, tags; what kind of
 * picture it is (picture, svg or animation), rigged, hidden. Sounds: the same first part, then its note, licence, what
 * kind of sound it is (music, sound effect, voiceover), scene voice, needs credit, and a scene voice's video title.</p>
 *
 * <p>It reads a stored entry as well as its page form: a picture's kind is worked out from its files, as the page form's is.</p>
 */
public final class MediaFindText {
    private MediaFindText() {}

    /** A scene's voice made for a video, named "<video> · scene n voice" (the page's isSceneVoice). */
    private static final Pattern SCENE_VOICE = Pattern.compile(" · scene \\d+ voice$");

    /** list: images or audio. */
    public static String of(String list, Map<String, Object> x) {
        List<String> b = new ArrayList<>(media(x));
        if (list.equals("audio")) audio(b, x); else image(b, x);
        return String.join(" ", b).toLowerCase(Locale.ROOT);
    }

    /** The page's mediaText: name, description, aliases, source, source tags, credit, creator, tags. The raw source
     *  stands for its shown name: each shown name has its raw one inside it ("Wikimedia Commons" and "commons"). */
    private static List<String> media(Map<String, Object> x) {
        List<String> b = new ArrayList<>();
        add(b, Util.str(x, Keys.NAME), Util.str(x, Keys.DESCRIPTION));
        for (Object a : Util.list(x.get(Keys.ALIASES))) add(b, String.valueOf(a));
        add(b, Util.str(x, Keys.SOURCE));
        b.addAll(Sources.of(x));
        add(b, Util.str(x, Keys.CREDIT), Util.str(x, CatalogKeys.CREATOR));
        for (Object t : Util.list(x.get(Keys.TAGS))) add(b, String.valueOf(t));
        return b;
    }

    /** The page's imgTagsOf after it: its kind, rigged, hidden, source tags, tags. */
    private static void image(List<String> b, Map<String, Object> x) {
        String k = imageKind(x);
        b.add(k.equals("svg") ? "svg" : k.equals("lottie") ? "animation" : "picture");
        if (shown(x.get(Keys.RIG))) b.add("rigged");
        if (shown(x.get(Keys.HIDDEN))) b.add("hidden");
        b.addAll(Sources.of(x));
        for (Object t : Util.list(x.get(Keys.TAGS))) add(b, String.valueOf(t));
    }

    /** The page's note, licence and audTagsOf after it, and a scene voice's video. */
    private static void audio(List<String> b, Map<String, Object> x) {
        String k = Util.str(x, Keys.KIND), lic = Util.str(x, CatalogKeys.LICENSE);
        add(b, Util.str(x, Keys.NOTE), lic);
        b.add(k.equals("voice") ? "voiceover" : k.equals("effect") ? "sound effect" : "music");
        boolean sceneVoice = sceneVoice(x);
        if (sceneVoice) b.add("scene voice");
        b.addAll(Sources.of(x));
        if (!lic.isEmpty() && !List.of("cc0", "pdm").contains(lic)) b.add("needs credit");
        for (Object t : Util.list(x.get(Keys.TAGS))) add(b, String.valueOf(t));
        if (sceneVoice) b.add(sceneVoiceVideo(x));
    }

    /** picture, svg or lottie, as {@link Library#imageOut} works it out. */
    public static String imageKind(Map<String, Object> x) {
        if (!Util.str(x, Keys.LOTTIE).isEmpty()) return "lottie";
        return Util.str(x, Keys.FILE).toLowerCase(Locale.ROOT).endsWith(".svg") ? "svg" : Util.str(x, Keys.FILE).isEmpty() && !Util.str(x, Keys.KIND).isEmpty() ? Util.str(x, Keys.KIND) : "picture";
    }

    /** (2026-12-29) Which tab of the Library a picture stands under (the page's imgShelf): lottie, scene3d, surface, 3d, svg, or
     *  flat for a picture that is none of them. */
    public static String shelf(Map<String, Object> x) {
        String k = imageKind(x);
        if (k.equals("lottie")) return k;
        if (CatalogSearch.isScene(x)) return "scene3d";
        if (Util.list(x.get(Keys.TAGS)).contains("surface material")) return "surface";
        if (Util.truthy(x, Keys.MODEL)) return "3d";
        return k.equals("svg") ? k : "flat";
    }

    /** music, voice or effect: a sound with no kind is music, as the page reads it. */
    public static String audioKind(Map<String, Object> x) {
        String k = Util.str(x, Keys.KIND);
        return k.isEmpty() ? "music" : k;
    }

    static boolean sceneVoice(Map<String, Object> x) {
        return Util.str(x, Keys.KIND).equals("voice") && (!Util.str(x, Keys.REEL).isEmpty() || SCENE_VOICE.matcher(Util.str(x, Keys.NAME)).find());
    }

    /** Its video's title, else its name without " · scene n voice", else "Other" (the page's sceneVoiceVideo). */
    static String sceneVoiceVideo(Map<String, Object> x) {
        Map<String, Object> reel = Util.str(x, Keys.REEL).isEmpty() ? null : Store.REELS.get(Util.str(x, Keys.REEL));
        String t = reel == null ? "" : Util.str(reel, Keys.TITLE);
        if (!t.isEmpty()) return t;
        String n = SCENE_VOICE.matcher(Util.str(x, Keys.NAME)).replaceAll("");
        return n.isEmpty() ? "Other" : n;
    }

    /** JavaScript's truth, as the page reads x.rig and x.hidden: an empty map or list counts. */
    private static boolean shown(Object v) {
        return v != null && !Boolean.FALSE.equals(v) && !"".equals(v) && !(v instanceof Number n && (n.doubleValue() == 0 || Double.isNaN(n.doubleValue())));
    }

    private static void add(List<String> b, String... parts) { for (String p : parts) if (p != null && !p.isEmpty()) b.add(p); }
}
