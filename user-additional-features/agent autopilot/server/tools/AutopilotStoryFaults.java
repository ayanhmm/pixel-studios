package pixelstudios.addons.autopilot.tools;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;

/**
 * (2026-12-24, found in a real chat run) What makes a new draft a weak video though the studio's check takes it. The models only
 * told of these went on without fixing them, so the writing model is given the draft back once with this list.
 */
public final class AutopilotStoryFaults {
    private AutopilotStoryFaults() {}

    /** A vertical video is a short: about 30 seconds unless the brief says another length. */
    static final int SHORT_SECONDS = 30;
    /** How far over its length a script may be before it goes back (70 words for 30 seconds). */
    static final double OVER = 1.17;
    /** From this many scenes on, one place for all of them is a fault. */
    static final int MANY_SCENES = 4;
    private static final Pattern LENGTH = Pattern.compile("(\\d{1,3})(?:\\s*(?:-|–|to)\\s*(\\d{1,3}))?[\\s-]*(seconds?|secs?|s|minutes?|mins?)\\b", Pattern.CASE_INSENSITIVE);

    /** What to put right in this draft, in words for the writing model; empty when nothing is. */
    public static List<String> in(Map<String, Object> doc, String brief, boolean tall) {
        List<String> out = new ArrayList<>();
        List<Map<String, Object>> scenes = Util.maps(doc.get(Keys.SCENES));
        if (scenes.isEmpty()) return out;
        int words = AutopilotDocumentFixes.spokenWords(doc), seconds = seconds(brief, tall), most = (int) Math.round(seconds * AutopilotDocumentFixes.WORDS_A_SECOND * OVER);
        if (seconds > 0 && words > most)
            out.add("the scenes speak " + words + " words, about " + Math.round(words / AutopilotDocumentFixes.WORDS_A_SECOND) + " seconds, but the video should last about " + seconds
                    + ": shorten the lines to at most " + most + " words in all, keeping the story and its turn");
        Map<String, Object> last = Util.map(scenes.get(scenes.size() - 1).get(Keys.IMAGES));
        if (shown(scenes).size() > 0 && Util.list(last.get(Keys.CHARACTERS)).isEmpty() && Util.list(last.get(Keys.THINGS)).isEmpty())
            out.add("the last scene shows nobody and nothing: put the character the story is about in it, acting its feeling");
        Set<String> places = new LinkedHashSet<>();
        for (Map<String, Object> s : scenes) places.add(Util.str(Util.map(s.get(Keys.IMAGES)), Keys.PLACE));
        if (scenes.size() >= MANY_SCENES && places.size() == 1 && !places.contains(""))
            out.add("all " + scenes.size() + " scenes have the same background: give at least one scene another place of the story, or the same place at another time of day (a Catalog picture, or a card with Generate settings)");
        out.addAll(AutopilotStillScenes.inDraft(scenes));   // (2026-12-24, the owner: "add a warning sort of check")
        // missing music alone isn't worth a whole rewrite (build_video asks for it, and one setting mends it): it only goes along
        if (!out.isEmpty() && words > 0 && Util.map(doc.get(Keys.BACKGROUND_MUSIC)).isEmpty())
            out.add("no background_music: add music that fits the story's mood, a sound from the Catalog, volume 8 to 15");
        return out;
    }

    /** The seconds the brief asks for (the longer end of a range), else {@link #SHORT_SECONDS} for a vertical video; 0: no length to hold it to. */
    static int seconds(String brief, boolean tall) {
        Matcher m = LENGTH.matcher(brief);
        if (!m.find()) return tall ? SHORT_SECONDS : 0;
        int n = Integer.parseInt(m.group(2) == null ? m.group(1) : m.group(2));
        return m.group(3).toLowerCase(java.util.Locale.ROOT).startsWith("m") ? n * 60 : n;
    }

    private static Set<String> shown(List<Map<String, Object>> scenes) {
        Set<String> out = new LinkedHashSet<>();
        for (Map<String, Object> s : scenes) for (Object o : Util.list(Util.map(s.get(Keys.IMAGES)).get(Keys.CHARACTERS))) out.add(String.valueOf(o));
        return out;
    }
}
