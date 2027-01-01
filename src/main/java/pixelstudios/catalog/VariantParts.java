package pixelstudios.catalog;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * (2026-12-29, the owner: "lets remove the rule and only show a warning in that case") A variant may have fewer moving parts than its
 * picture's default (a lying pose with no hand to be seen, a flat photo): it is saved, and this says in plain words what it hasn't.
 * What it means for one scene's movements is {@link pixelstudios.videos.VariantMovementWarnings}.
 */
public final class VariantParts {
    private VariantParts() {}

    /** Parts that have positions of their own (mouth-a, eyes-closed…): named once when a drawing has none of them. */
    private static final List<String> LAYERED = List.of("mouth", "eyes", "brows");

    /** The parts in words, each once: arm-l is "left arm", all the mouth's shapes "mouth" when the drawing has no mouth at all. */
    public static List<String> words(Collection<?> parts, Collection<?> have) {
        Set<String> out = new LinkedHashSet<>();
        for (Object o : parts) {
            String p = String.valueOf(o), base = p.contains("-") ? p.substring(0, p.indexOf('-')) : p;
            boolean none = LAYERED.contains(base) && have.stream().noneMatch(h -> String.valueOf(h).equals(base) || String.valueOf(h).startsWith(base + "-"));
            if (none) out.add(base);
            else if (p.endsWith("-l")) out.add("left " + p.substring(0, p.length() - 2).replace('-', ' '));
            else if (p.endsWith("-r")) out.add("right " + p.substring(0, p.length() - 2).replace('-', ' '));
            else out.add(p.replace('-', ' '));
        }
        return new ArrayList<>(out);
    }

    /** "left arm", "left arm or tail", "left arm, tail or mouth". */
    public static String anyOf(List<String> words) {
        int n = words.size();
        return n < 2 ? String.join("", words) : String.join(", ", words.subList(0, n - 1)) + " or " + words.get(n - 1);
    }

    /** What this variant lacks of the default's parts, as a sentence; "" when it has them all. */
    public static String warning(Map<String, Object> img, List<?> have) {
        List<String> miss = Variants.missing(img, have);
        if (miss.isEmpty()) return "";
        if (have == null || have.isEmpty()) return WarningList.text("variant-lacks-parts", "none", Map.of());   // (2027-01-01) words in configs/lists/warnings.json
        List<String> w = words(miss, have);
        return WarningList.text("variant-lacks-parts", w.size() == 1 ? "one" : "many", Map.of("parts", anyOf(w)));
    }

    /** The page copy of a picture, with a warning when the variant just saved (null: the default) lacks parts. */
    public static Map<String, Object> answer(Map<String, Object> img, Map<String, Object> v) {
        Map<String, Object> out = Library.imageOut(img);
        String w = v == null ? "" : warning(img, Util.list(v.get(Keys.RIG)));
        if (!w.isEmpty()) out.put(Keys.WARNING, w);
        return out;
    }

    /** The same when the default changed: a new default with fewer parts than the one before it is what the others are compared with now. */
    public static Map<String, Object> newDefault(Map<String, Object> img, Map<String, Object> was) {
        Map<String, Object> out = Library.imageOut(img);
        List<Object> have = Util.list(img.get(Keys.RIG)), gone = new ArrayList<>(Util.list(was.get(Keys.RIG)));
        gone.removeAll(have);
        if (!gone.isEmpty()) out.put(Keys.WARNING, "The default has no " + (have.isEmpty() ? "moving parts" : anyOf(words(gone, have))) + " now, which “" + Util.str(was, Keys.NAME)
                + "” has: movements that use " + (gone.size() == 1 ? "it" : "them") + " won't play where the default is shown, and the other variants are compared with this default from now on.");
        return out;
    }
}
