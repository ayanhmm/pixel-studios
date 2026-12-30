package pixelstudios.scenes;

import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * (2026-12-30, owner) Named marks on a scene: {@code time_marks = {<name>: {label, times: [s, …]}}}, lists of times from the
 * scene's start that an add-on may write (Audio bridge writes a song's beats under "beats" and "strong"). They are saved with
 * the video as plain times, so a video plays and compiles the same without the add-on that wrote them. Each time is a moment
 * like a word ({@code mark:<name>:<n>|first|last}, accepted wherever a sound's moment is: SoundMoments.SFX_WHEN); a moment
 * the scene doesn't have falls back to the item's own seconds and the video's Alerts name it (static/js/scene-render/time-marks.js).
 */
public final class TimeMarks {
    private TimeMarks() {}

    /** At most this many lists, each at most MAX_TIMES times from 0 to MAX_SECONDS; a label at most MAX_LABEL characters. */
    public static final int MAX_LISTS = 8, MAX_TIMES = 400, MAX_SECONDS = 600, MAX_LABEL = 60;
    public static final Pattern NAME = Pattern.compile("[a-z][a-z0-9-]{0,23}");
    static final String LABEL = "label", TIMES = "times";

    /** Why a scene's time_marks can't be saved, or null (null and {} take them away). */
    public static String error(Object v) {
        if (v == null || "".equals(v)) return null;
        if (!(v instanceof Map<?, ?> m)) return "time_marks is a map of named lists: {\"beats\": {\"label\": \"Beats\", \"times\": [0.5, 1.0]}}";
        if (m.size() > MAX_LISTS) return "time_marks holds at most " + MAX_LISTS + " lists";
        for (Map.Entry<?, ?> e : m.entrySet()) {
            String name = String.valueOf(e.getKey());
            if (!NAME.matcher(name).matches()) return "a time mark's name is a-z, 0-9 and -, starting with a letter, up to 24 characters: " + (name.length() > 30 ? name.substring(0, 30) + "…" : name);
            if (!(e.getValue() instanceof Map<?, ?> list)) return "time mark \"" + name + "\" is {\"label\": …, \"times\": […]}";
            Object label = list.get(LABEL);
            if (label != null && (!(label instanceof String s) || s.length() > MAX_LABEL)) return "time mark \"" + name + "\": its label is text of at most " + MAX_LABEL + " characters";
            if (!(list.get(TIMES) instanceof List<?> ts) || ts.size() > MAX_TIMES) return "time mark \"" + name + "\": times is a list of at most " + MAX_TIMES + " seconds";
            for (Object t : ts)
                if (!(t instanceof Number n) || !Double.isFinite(n.doubleValue()) || n.doubleValue() < 0 || n.doubleValue() > MAX_SECONDS) return "time mark \"" + name + "\": each time is 0 to " + MAX_SECONDS + " seconds from the scene's start";
        }
        return null;
    }

    /** The marks as saved: times in order (to the millisecond), lists with no times left out; null when nothing is left. */
    public static Map<String, Object> clean(Object v) {
        if (!(v instanceof Map<?, ?> m)) return null;
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<?, ?> e : m.entrySet()) {
            Map<String, Object> list = Util.map(e.getValue());
            List<Double> ts = new ArrayList<>();
            for (Object t : Util.list(list.get(TIMES))) if (t instanceof Number n) ts.add(Math.round(n.doubleValue() * 1000) / 1000.0);
            if (ts.isEmpty()) continue;
            ts.sort(null);
            Map<String, Object> one = new LinkedHashMap<>();
            if (list.get(LABEL) instanceof String s && !s.isBlank()) one.put(LABEL, s.strip());
            one.put(TIMES, ts);
            out.put(String.valueOf(e.getKey()), one);
        }
        return out.isEmpty() ? null : out;
    }
}
