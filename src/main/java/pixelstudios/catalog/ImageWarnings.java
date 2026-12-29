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
 * What may go wrong when a Catalog picture is used in a scene, found without drawing it: a rigged character with no eyes
 * (it never blinks), one eye only, no mouth (it can't talk), no head (it can't nod), a variant missing parts its movements
 * use, and a picture whose file is gone. Each is {kind, text}; the page shows them on the picture's card and in its ✎ Edit,
 * and the video's warnings (VideoWarnings, and the clips editor's ⚠) list them for each scene that shows the picture.
 * Warnings only: nothing is stopped by them. The face and head warnings are for characters only (2026-12-19, isCharacter):
 * a rigged thing or place has no eyes to miss.
 */
public final class ImageWarnings {
    private ImageWarnings() {}

    public static final String KIND = "Picture", DRAWN_BLACK = "Drawn black", VARIANT_PARTS = "Variant missing parts";
    static final List<String> EYES = List.of("eyes", "eye-l", "eye-r");
    /** The movable parts only a character has (Aspects: tagged character alone). */
    static final List<String> CHARACTER_PARTS = List.of("head", "brows", "mouth", "arm-l", "arm-r", "leg-l", "leg-r", "ear-l", "ear-r");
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
        String black = drawnBlack(img, rig);
        if (!black.isEmpty()) out.add(warn(DRAWN_BLACK, "Its drawing is broken: " + black + ". Draw it again (✎ Edit) or pick another picture."));
        if (rig.isEmpty()) return out;
        if (isCharacter(img, rig)) faceWarnings(rig, out);
        for (Map<String, Object> v : Variants.list(img)) {
            List<String> miss = Variants.missing(img, Util.list(v.get(Keys.RIG)));
            if (!miss.isEmpty() && !Util.truthy(v, Keys.DEFAULT))
                out.add(warn(VARIANT_PARTS, "Its variant “" + Util.str(v, Keys.NAME) + "”: " + VariantParts.warning(img, Util.list(v.get(Keys.RIG)))));
        }
        return out;
    }

    /** (2026-12-24) A drawing that comes out black, or "": colours lost by a mistake in its code, or a character with hardly any (a plain black icon is meant that way). */
    private static String drawnBlack(Map<String, Object> img, List<String> rig) {
        String file = Util.str(img, Keys.FILE);
        if (!file.toLowerCase(java.util.Locale.ROOT).endsWith(".svg")) return "";
        DrawingCheck.Found f = DrawingCheck.of(Config.ud().resolve(file));
        if (f == null) return "";
        return f.lostColours() || f.mostlyBlack() && (!rig.isEmpty() || Util.list(img.get(Keys.TAGS)).contains("character")) ? DrawingCheck.problem(f) : "";
    }

    /** (2026-12-19, the owner: "absence of eyes … should only appear for 'characters' that are 'rigged' and not all 'rigged'")
     *  Whether a rigged picture is a character: its tags say so (character, person, animal…), or, with no kind in its tags,
     *  its rig has a part only a character has (head, brows, mouth, arms, legs, ears). A rigged tree, lamp or windmill
     *  (leaves, flame, spin, glow…), or one tagged as a place or thing, is not. */
    static boolean isCharacter(Map<String, Object> img, List<String> rig) {
        if (CatalogFill.knowsKindFromTags(img)) return "character".equals(CatalogFill.kind(img));
        return rig.stream().anyMatch(p -> CHARACTER_PARTS.contains(p) || MOUTH.contains(p) || p.startsWith("mouth-") || p.startsWith("brows-"));
    }

    private static void faceWarnings(List<String> rig, List<Map<String, Object>> out) {
        boolean eyes = rig.stream().anyMatch(p -> EYES.contains(p) || p.startsWith("eyes-"));
        if (!eyes) out.add(warn("Missing eyes", "It's rigged but has no eyes (a part named eyes, or eye-l and eye-r), so it never blinks. Name its eyes in the SVG and add it again."));
        else if (rig.contains("eye-l") != rig.contains("eye-r") && !rig.contains("eyes"))
            out.add(warn("One eye only", "It has " + (rig.contains("eye-l") ? "eye-l but no eye-r" : "eye-r but no eye-l") + ", so only one eye blinks. Name the other eye in the SVG."));
        if (rig.stream().noneMatch(MOUTH::contains))
            out.add(warn("Missing mouth", "It's rigged but has no mouth (mouth-open, or the mouth shapes mouth-a to mouth-h), so it can't talk or follow the voice."));
        if (!rig.contains("head"))
            out.add(warn("Missing head", "It's rigged but has no head part, so it can't nod or turn its head."));
    }

    /** The warnings of the Catalog picture a scene shows by this id (a card of the video's that uses one, or older, the picture's own id). */
    public static List<Map<String, Object>> ofScenePicture(Map<String, Object> reel, String id) {
        Map<String, Object> card = Story.item(reel, id);
        String lib = card != null ? Util.str(card, Keys.LIBRARY) : Cards.ownPicture(reel, id) ? id : "";
        Map<String, Object> img = lib.isEmpty() ? null : pixelstudios.store.Store.IMAGES.get(lib);
        return img == null ? List.of() : Alerts.ofItem(img, of(img)).on();   // (2026-12-29) without those turned off, with the owner's own
    }
}
