package pixelstudios.addons.voicestudio.api;

import pixelstudios.util.Keys;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The sfxr / jsfxr format: its fixed parameter list, and the kinds of sound it can draw. */
public final class SfxrFormat {
    private SfxrFormat() {}

    /** name, min, max, neutral: the format's fixed parameter list. */
    public record Param(String name, double min, double max, double neutral) {}
    public static final List<Param> PARAMS = List.of(
        new Param("p_env_attack", 0, 1, 0), new Param("p_env_sustain", 0, 1, 0.3), new Param("p_env_punch", 0, 1, 0), new Param("p_env_decay", 0, 1, 0.4),
        new Param("p_base_freq", 0, 1, 0.3), new Param("p_freq_limit", 0, 1, 0), new Param("p_freq_ramp", -1, 1, 0), new Param("p_freq_dramp", -1, 1, 0),
        new Param("p_vib_strength", 0, 1, 0), new Param("p_vib_speed", 0, 1, 0), new Param("p_arp_mod", -1, 1, 0), new Param("p_arp_speed", 0, 1, 0),
        new Param("p_duty", 0, 1, 0), new Param("p_duty_ramp", -1, 1, 0), new Param("p_repeat_speed", 0, 1, 0),
        new Param("p_pha_offset", -1, 1, 0), new Param("p_pha_ramp", -1, 1, 0),
        new Param("p_lpf_freq", 0, 1, 1), new Param("p_lpf_ramp", -1, 1, 0), new Param("p_lpf_resonance", 0, 1, 0),
        new Param("p_hpf_freq", 0, 1, 0), new Param("p_hpf_ramp", -1, 1, 0), new Param("sound_vol", 0, 1, 0.5));
    public static final List<String> PRESETS = List.of("coin", "laser", "explosion", "powerup", "hit", "jump", "blip");
    public static final Map<String, String[]> PRESET_INFO = new LinkedHashMap<>();
    static {
        PRESET_INFO.put(VoiceStudioKeys.COIN, new String[]{"Coin", "A bright pickup: a short rising ping."});
        PRESET_INFO.put(VoiceStudioKeys.LASER, new String[]{"Laser", "A shot: a tone that falls fast."});
        PRESET_INFO.put(VoiceStudioKeys.EXPLOSION, new String[]{"Explosion", "A boom: rumbling noise that fades."});
        PRESET_INFO.put(VoiceStudioKeys.POWERUP, new String[]{"Power-up", "A rising sweep: a reward, a level up."});
        PRESET_INFO.put(Keys.HIT, new String[]{"Hit", "A short hurt or impact."});
        PRESET_INFO.put(VoiceStudioKeys.JUMP, new String[]{"Jump", "A quick rising chirp."});
        PRESET_INFO.put(VoiceStudioKeys.BLIP, new String[]{"Blip", "A tiny menu click."});
    }
}
