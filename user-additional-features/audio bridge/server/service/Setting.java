package pixelstudios.addons.audiobridge.service;

import pixelstudios.addons.audiobridge.api.AudioBridgeKeys;
import pixelstudios.addons.audiobridge.beats.StrongBeats;
import pixelstudios.util.Util;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The add-on's field on a video: {audio, from, to, bar, snap, beats_made}. Checked here, cleaned to plain values. */
public final class Setting {
    private Setting() {}

    static final List<String> SNAPS = List.of(AudioBridgeKeys.SNAP_OFF, AudioBridgeKeys.SNAP_ALL, AudioBridgeKeys.SNAP_STRONG);

    /** Why it can't be kept on a video, or null. The song needn't be in this studio (a video brought from another keeps it). */
    public static String error(Object o) {
        if (o == null) return null;
        if (!(o instanceof Map<?, ?>)) return "audio_bridge must be {audio, from, to?, bar?, snap?} or null";
        Map<String, Object> m = Util.map(o);
        if (!Util.str(m, AudioBridgeKeys.AUDIO).matches("[A-Za-z0-9_-]{1,80}")) return "audio_bridge needs the song's id (audio)";
        double from = Util.num(m, AudioBridgeKeys.FROM), to = Util.num(m, AudioBridgeKeys.TO);
        if (from < 0 || from > AudioBridgeKeys.LONGEST) return "from is 0 to 600 seconds into the song";
        if (to != 0 && (to < from + 1 || to > AudioBridgeKeys.LONGEST)) return "to is at least a second after from, and at most 600";
        if (m.get(AudioBridgeKeys.BAR) != null && !StrongBeats.allowed((int) Util.num(m, AudioBridgeKeys.BAR))) return "bar is 3, 4, 6, 7 or 8 beats";
        if (m.get(AudioBridgeKeys.SNAP) != null && !SNAPS.contains(Util.str(m, AudioBridgeKeys.SNAP))) return "snap is off, all or strong";
        return wasError(m.get(AudioBridgeKeys.WAS));
    }

    /** Cleaned: only its own keys, rounded. Call after {@link #error} said null. */
    public static Map<String, Object> clean(Map<String, Object> m) {
        Map<String, Object> out = Util.obj(AudioBridgeKeys.AUDIO, Util.str(m, AudioBridgeKeys.AUDIO), AudioBridgeKeys.FROM, Util.round3(Util.num(m, AudioBridgeKeys.FROM)),
                AudioBridgeKeys.TO, Util.round3(Util.num(m, AudioBridgeKeys.TO)), AudioBridgeKeys.BAR, m.get(AudioBridgeKeys.BAR) == null ? 4 : (int) Util.num(m, AudioBridgeKeys.BAR),
                AudioBridgeKeys.SNAP, m.get(AudioBridgeKeys.SNAP) == null ? AudioBridgeKeys.SNAP_ALL : Util.str(m, AudioBridgeKeys.SNAP),
                AudioBridgeKeys.BEATS_MADE, Util.str(m, AudioBridgeKeys.BEATS_MADE));
        if (m.get(AudioBridgeKeys.WAS) instanceof Map<?, ?> was) out.put(AudioBridgeKeys.WAS, new LinkedHashMap<>(Util.map(was)));
        return out;
    }

    /** The lengths before the first cut: {scene: seconds, or 0 for as long as its voice}. */
    static String wasError(Object o) {
        if (o == null) return null;
        if (!(o instanceof Map<?, ?> m)) return "was is {scene: seconds, or 0}";
        for (Object v : m.values()) if (!(v instanceof Number n) || n.doubleValue() != 0 && (n.doubleValue() < 0.5 || n.doubleValue() > 600)) return "was: a length is 0, or 0.5 to 600 seconds";
        return null;
    }
}
