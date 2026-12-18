package pixelstudios.catalog;

import pixelstudios.config.Config;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * (2026-12-18, the owner: "a warnings system for creating images too, e.g. a warning for rigged images if eyes are missing")
 * What may go wrong when a Catalog picture is used in a scene, found without drawing it: a rigged picture with no eyes
 * (it never blinks), one eye only, no mouth (it can't talk), no head (it can't nod), a variant missing parts its movements
 * use, and a picture whose file is gone. Each is {kind, text}; the page shows them on the picture's card and in its ✎ Edit,
 * and the video's warnings (VideoWarnings, and the clips editor's ⚠) list them for each scene that shows the picture.
 * Warnings only: nothing is stopped by them.
 */
public final class ImageWarnings {
    private ImageWarnings() {}

    public static final String KIND = "Picture";
    static final List<String> EYES = List.of("eyes", "eye-l", "eye-r");
    static final List<String> MOUTH = List.of("mouth", "mouth-open", "mouth-a", "mouth-b", "mouth-c", "mouth-d", "mouth-e", "mouth-f", "mouth-g", "mouth-h");

    private static Map<String, Object> warn(String kind, String text) { return Util.obj(Keys.KIND, kind, Keys.TEXT, text); }

    /** The warnings of one Catalog picture (its stored entry); empty when there are none. */
    public static List<Map<String, Object>> of(Map<String, Object> img) {
        List<Map<String, Object>> out = new ArrayList<>();
        if (img == null) return out;
        String file = Util.str(img, Keys.FILE);
        if (!file.isBlank() && !Files.isRegularFile(Config.ud().resolve(file)))
            out.add(warn("Missing file", "Its file is gone, so scenes show nothing in its place. Add the picture again (✎ Edit → Variants → ⬆ Upload) or pick another."));
        if (Util.truthy(img, Keys.MODEL)) return out;   // a 3D model's parts are its bones: not checked here
        List<String> rig = new ArrayList<>();
        for (Object p : Util.list(img.get(Keys.RIG))) rig.add(String.valueOf(p));
        if (rig.isEmpty()) return out;
        boolean eyes = rig.stream().anyMatch(p -> EYES.contains(p) || p.startsWith("eyes-"));
        if (!eyes) out.add(warn("Missing eyes", "It's rigged but has no eyes (a part named eyes, or eye-l and eye-r), so it never blinks. Name its eyes in the SVG and add it again."));
        else if (rig.contains("eye-l") != rig.contains("eye-r") && !rig.contains("eyes"))
            out.add(warn("One eye only", "It has " + (rig.contains("eye-l") ? "eye-l but no eye-r" : "eye-r but no eye-l") + ", so only one eye blinks. Name the other eye in the SVG."));
        if (rig.stream().noneMatch(MOUTH::contains))
            out.add(warn("Missing mouth", "It's rigged but has no mouth (mouth-open, or the mouth shapes mouth-a to mouth-h), so it can't talk or follow the voice."));
        if (!rig.contains("head"))
            out.add(warn("Missing head", "It's rigged but has no head part, so it can't nod or turn its head."));
        for (Map<String, Object> v : Variants.list(img)) {
            List<String> miss = Variants.missing(img, Util.list(v.get(Keys.RIG)));
            if (!miss.isEmpty() && !Util.truthy(v, Keys.DEFAULT))
                out.add(warn("Variant missing parts", "Its variant “" + Util.str(v, Keys.NAME) + "” has no " + String.join(", ", miss) + ", so those movements don't play on it."));
        }
        return out;
    }

    /** The warnings of the Catalog picture a scene shows by this id (a card of the video's that uses one, or older, the picture's own id). */
    public static List<Map<String, Object>> ofScenePicture(Map<String, Object> reel, String id) {
        Map<String, Object> card = Story.item(reel, id);
        String lib = card != null ? Util.str(card, Keys.LIBRARY) : Cards.ownPicture(reel, id) ? id : "";
        return lib.isEmpty() ? List.of() : of(pixelstudios.store.Store.IMAGES.get(lib));
    }
}
