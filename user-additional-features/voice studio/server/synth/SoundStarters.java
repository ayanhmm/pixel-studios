package pixelstudios.addons.voicestudio.synth;

import pixelstudios.addons.voicestudio.api.VoiceStudioKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.Map;
import java.util.List;

/** The sound effects every studio starts with. */
public final class SoundStarters {
    private SoundStarters() {}

    private static Map<String, Object> L(Object... kv) { return Util.obj(kv); }
    private static Map<String, Object> R(double length, double reverb, Object... layers) { return Util.obj(Keys.LENGTH, length, Keys.REVERB, reverb, VoiceStudioKeys.SEED, 1, Keys.LAYERS, List.of(layers)); }
    private static Map<String, Object> starter(String id, String name, String about, Map<String, Object> recipe) { return Util.obj(Keys.ID, id, Keys.NAME, name, VoiceStudioKeys.ABOUT, about, Keys.RECIPE, recipe); }
    /** Ready recipes to start from (each is a copy: change it freely). */
    public static final List<Map<String, Object>> STARTERS = List.of(
        starter("bell", "Bell", "A struck bell: three tones that ring at different lengths, and a tiny click.",
            R(3.5, 20, L("freq", 880, "decay", 1.6, "gain", 60), L("freq", 2428, "decay", 0.9, "gain", 30), L("freq", 4752, "decay", 0.4, "gain", 15),
                L("source", "noise-white", "decay", 0.01, "attack", 0.001, "gain", 25, "filter", L("type", "high", "freq", 3000)))),
        starter("whoosh", "Whoosh", "Air rushing past: noise swelling up and fading, its filter sweeping upward.",
            R(1.6, 15, L("source", "noise-white", "attack", 0.5, "hold", 0.1, "decay", 0.4, "release", 0.3, "gain", 70, "filter", L("type", "band", "freq", 300, "freq_end", 4000, "q", 1.2)))),
        starter("drum", "Drum hit", "A low drum: a tone that drops fast, and a short thump of noise.",
            R(1.0, 8, L("freq", 160, "freq_end", 45, "harmonics", 2, "attack", 0.001, "decay", 0.18, "gain", 90),
                L("source", "noise-white", "attack", 0.001, "decay", 0.02, "gain", 30, "filter", L("type", "low", "freq", 3000)))),
        starter("impact", "Impact", "A heavy hit: rumbling low noise, a deep falling tone and a sharp crack.",
            R(2.5, 25, L("source", "noise-brown", "attack", 0.002, "decay", 0.5, "gain", 80, "filter", L("type", "low", "freq", 400, "freq_end", 120)),
                L("freq", 70, "freq_end", 35, "attack", 0.002, "decay", 0.5, "gain", 80),
                L("source", "noise-white", "attack", 0.001, "decay", 0.04, "gain", 25, "filter", L("type", "high", "freq", 1500)))),
        starter("zap", "Laser zap", "A quick falling zap: a bright buzzing tone that drops in pitch.",
            R(0.5, 0, L("source", "square", "freq", 2200, "freq_end", 180, "attack", 0.001, "decay", 0.15, "gain", 50, "filter", L("type", "low", "freq", 6000)))),
        starter("ding", "Coin ding", "Two bright notes one after the other: a pickup, a reward.",
            R(1.4, 10, L("freq", 1318, "decay", 0.35, "gain", 60), L("freq", 1975, "start", 0.08, "decay", 0.6, "gain", 60))),
        starter("wind", "Wind bed", "A slow wind: two layers of soft noise swelling and fading, their filters drifting.",
            R(8, 20, L("source", "noise-pink", "attack", 2, "hold", 3, "decay", 3, "release", 2, "gain", 70, "filter", L("type", "band", "freq", 250, "freq_end", 900, "q", 0.7)),
                L("source", "noise-pink", "start", 1, "attack", 2, "hold", 3, "decay", 3, "release", 2, "gain", 40, "filter", L("type", "band", "freq", 900, "freq_end", 400, "q", 0.7)))),
        starter("heartbeat", "Heartbeat", "Lub-dub, lub-dub: two low thumps, twice.",
            R(2.2, 5, L("freq", 60, "harmonics", 2, "attack", 0.004, "decay", 0.1, "gain", 90, "release", 0.05, "dur", 0.3, "repeat", L("count", 2, "every", 1.1)),
                L("freq", 50, "harmonics", 2, "start", 0.28, "attack", 0.004, "decay", 0.1, "gain", 70, "release", 0.05, "dur", 0.3, "repeat", L("count", 2, "every", 1.1)))));
}
