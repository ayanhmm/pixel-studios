package pixelstudios.templates;

import pixelstudios.catalog.Movements;
import pixelstudios.catalog.SoundMoments;
import pixelstudios.templates.api.TemplateKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Ranges;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * (2026-12-24) The moments a character or thing of a scene is timed on, beyond its actions: its way in, way out and path
 * may say {when, offset?} (a word, someone's action) instead of seconds, and part_times
 * [{part, show, when, offset?}] makes a part of its picture go, or appear, at one (a thing dropped, taken off or handed
 * over). The page draws them (scene-render/timing.js).
 */
final class MemberMoments {
    private MemberMoments() {}

    static final String PART_TIMES = "part_times";
    static final int MAX_PART_TIMES = 8;
    private static final List<String> PHASES = List.of(TemplateKeys.ENTER, TemplateKeys.EXIT, Keys.PATH);

    /** What is wrong with a member's moments; null when they're fine. */
    static String error(Map<String, Object> member) {
        for (String phase : PHASES) {
            if (!(member.get(phase) instanceof Map)) continue;
            Map<String, Object> p = Util.map(member.get(phase));
            if (p.get(Keys.WHEN) == null && p.get(Keys.OFFSET) != null) return phase + ".offset goes with a when (the moment it's counted from)";
            String bad = p.get(Keys.WHEN) == null ? null : momentError(phase, p);
            if (bad != null) return bad;
        }
        Object times = member.get(PART_TIMES);
        if (times == null) return null;
        if (!(times instanceof List) || Util.list(times).size() > MAX_PART_TIMES) return PART_TIMES + " is a list of at most " + MAX_PART_TIMES + " {part, show, when, offset?}";
        for (Object o : Util.list(times)) {
            if (!(o instanceof Map)) return "each of " + PART_TIMES + " is {part, show, when, offset?}";
            Map<String, Object> x = Util.map(o);
            for (String k : x.keySet()) if (!List.of(Keys.PART, "show", Keys.WHEN, Keys.OFFSET).contains(k)) return PART_TIMES + ": only part, show, when and offset, not '" + k + "'";
            if (!Util.str(x, Keys.PART).matches(Movements.PART_RE)) return PART_TIMES + ": part names one of its picture's parts (held, leg-l…)";
            if (!(x.get("show") instanceof Boolean)) return PART_TIMES + ": show is true (the part appears then) or false (it goes then)";
            String bad = momentError(PART_TIMES, x);
            if (bad != null) return bad;
        }
        return null;
    }

    private static String momentError(String what, Map<String, Object> x) {
        if (!SoundMoments.SFX_WHEN.matcher(Util.str(x, Keys.WHEN)).matches())
            return what + ".when is a moment like a sound's: start, end, text, word:<n>, in:characters.<n>, action:characters.<n>.<k>, pathend:things.<n>…";
        if (x.get(Keys.OFFSET) != null && (!(x.get(Keys.OFFSET) instanceof Number) || !Ranges.inRange(x.get(Keys.OFFSET), -5, 30))) return what + ".offset is -5–30 s";
        return null;
    }

    /** The parts of a member that hold a moment in "when" (the maps themselves, to be changed in place). */
    static List<Object> timed(Map<String, Object> member) {
        List<Object> out = new ArrayList<>(Util.list(member.get(Keys.ACTIONS)));
        out.addAll(Util.list(member.get(PART_TIMES)));
        for (String phase : PHASES) if (member.get(phase) instanceof Map<?, ?> p && p.get(Keys.WHEN) != null) out.add(p);
        return out;
    }
}
