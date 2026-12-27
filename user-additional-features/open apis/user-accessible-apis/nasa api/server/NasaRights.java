package pixelstudios.addons.openapis.nasa;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Whose a NASA library item is, as far as its own words say. NASA's media guidelines (read 2026-12-27): its material is
 * generally not under copyright, but an item can be someone else's, and then its description names the owner. There is no
 * field for it, so the words are read. Nothing here calls an item public domain.
 */
public final class NasaRights {
    private NasaRights() {}

    /** Words about a video's music or narrator: the studio keeps no sound, so whose they are doesn't matter. */
    private static final Pattern SOUND = Pattern.compile("(?i)\\b(music|song|soundtrack|narrat\\w+|universal production|killer tracks)\\b[^.\\n]*");
    /** Words that sound like an owner's mark and aren't one. */
    private static final Pattern HARMLESS = Pattern.compile("(?i)\\b(not|no|without|free of)\\s+(protected by\\s+|subject to\\s+|under\\s+|any\\s+)?copyright\\w*|courtesy( of)?:?\\s+(the\\s+)?NASA\\b");
    private static final Pattern OWNED = Pattern.compile("(?i)copyright|©|\\(c\\)\\s*\\d{4}|all rights reserved|used with permission|\\bcourtesy\\b|for general release|educational use only");
    /** Agencies, companies and picture desks: an item credited to one of them, and not to NASA too, is theirs. */
    private static final Pattern PARTNER = Pattern.compile("\\b(ESA|JAXA|CSA|ISRO|Roscosmos|SpaceX|Boeing|Blue Origin|Rocket Lab|ULA|United Launch Alliance|Northrop Grumman|Lockheed Martin|Getty|Reuters|AP Photo)\\b");
    private static final Pattern EMBLEM = Pattern.compile("(?i)\\b(logos?|logotype|insignia|emblems?|meatball)\\b|\\bpatch(es)?\\b");

    /** What to check before using it, or "" when its words name no other owner. */
    static String warning(String title, String description, String creator) {
        String words = HARMLESS.matcher(SOUND.matcher(description + "\n" + creator).replaceAll(" ")).replaceAll(" ");
        Matcher m = OWNED.matcher(words);
        if (m.find()) return "Its description names another owner: “" + around(words, m.start(), m.end()) + "”. NASA can't give permission for it: ask them, or pick another.";
        m = PARTNER.matcher(creator);
        if (m.find() && !creator.toUpperCase(java.util.Locale.ROOT).contains("NASA")) return "It's credited to " + creator + ", not NASA, so their rules apply: check them, or pick another.";
        if (EMBLEM.matcher(title).find()) return "It looks like a logo, emblem or mission patch: NASA's are protected and need its permission.";
        return "";
    }

    /** The words around a mark, cut at spaces. */
    private static String around(String s, int from, int to) {
        int a = Math.max(0, from - 40), b = Math.min(s.length(), to + 80);
        while (a > 0 && a < from && s.charAt(a) != ' ') a++;
        while (b < s.length() && b > to && s.charAt(b) != ' ') b--;
        return s.substring(a, b).replaceAll("\\s+", " ").strip();
    }
}
