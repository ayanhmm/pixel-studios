package pixelstudios.addons.voicestudio.synth;

import pixelstudios.addons.voicestudio.api.VoiceStudioKeys;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

/** sfxr's generators: a random sound of one kind. */
public final class SfxrPresets {
    private SfxrPresets() {}

    // ------------------------------------------------------------ the generators (sfxr's own recipes for each kind)

    private static double r(Random z) { return z.nextDouble(); }
    private static int rn(Random z, int n) { return z.nextInt(n + 1); }   // 0..n, as sfxr's rnd(n)

    /** A random sound of one kind, drawn as sfxr's generators do (ranges follow the original). */
    public static Map<String, Object> generate(String kind, Random z) {
        Map<String, Object> m = new LinkedHashMap<>();
        switch (kind) {
            case "coin": {
                m.put(VoiceStudioKeys.P_BASE_FREQ, 0.4 + r(z) * 0.5); m.put(VoiceStudioKeys.P_ENV_ATTACK, 0.0); m.put(VoiceStudioKeys.P_ENV_SUSTAIN, r(z) * 0.1); m.put(VoiceStudioKeys.P_ENV_DECAY, 0.1 + r(z) * 0.4); m.put(VoiceStudioKeys.P_ENV_PUNCH, 0.3 + r(z) * 0.3);
                if (rn(z, 1) == 1) { m.put(VoiceStudioKeys.P_ARP_SPEED, 0.5 + r(z) * 0.2); int num = rn(z, 7) + 1, den = num + rn(z, 7) + 2; m.put(VoiceStudioKeys.P_ARP_MOD, (double) num / den); }
                break;
            }
            case "laser": {
                int wt = rn(z, 2);
                if (wt == 2 && rn(z, 1) == 1) wt = rn(z, 1);
                m.put(VoiceStudioKeys.WAVE_TYPE, wt);
                if (rn(z, 2) == 0) { double b = 0.3 + r(z) * 0.6; m.put(VoiceStudioKeys.P_BASE_FREQ, b); m.put(VoiceStudioKeys.P_FREQ_LIMIT, r(z) * 0.1); m.put(VoiceStudioKeys.P_FREQ_RAMP, -0.35 - r(z) * 0.3); }
                else { double b = 0.5 + r(z) * 0.5; m.put(VoiceStudioKeys.P_BASE_FREQ, b); m.put(VoiceStudioKeys.P_FREQ_LIMIT, Math.max(0.2, b - 0.2 - r(z) * 0.6)); m.put(VoiceStudioKeys.P_FREQ_RAMP, -0.15 - r(z) * 0.2); }
                if (wt == 0 && rn(z, 1) == 1) { m.put(VoiceStudioKeys.P_DUTY, r(z) * 0.5); m.put(VoiceStudioKeys.P_DUTY_RAMP, r(z) * 0.2); } else { m.put(VoiceStudioKeys.P_DUTY, 0.4 + r(z) * 0.5); m.put(VoiceStudioKeys.P_DUTY_RAMP, -r(z) * 0.7); }
                m.put(VoiceStudioKeys.P_ENV_ATTACK, 0.0); m.put(VoiceStudioKeys.P_ENV_SUSTAIN, 0.1 + r(z) * 0.2); m.put(VoiceStudioKeys.P_ENV_DECAY, r(z) * 0.4);
                if (rn(z, 1) == 1) m.put(VoiceStudioKeys.P_ENV_PUNCH, r(z) * 0.3);
                if (rn(z, 2) == 0) { m.put(VoiceStudioKeys.P_PHA_OFFSET, r(z) * 0.2); m.put(VoiceStudioKeys.P_PHA_RAMP, -r(z) * 0.2); }
                if (rn(z, 1) == 1) m.put(VoiceStudioKeys.P_HPF_FREQ, r(z) * 0.3);
                break;
            }
            case "explosion": {
                m.put(VoiceStudioKeys.WAVE_TYPE, 3);
                if (rn(z, 1) == 1) { m.put(VoiceStudioKeys.P_BASE_FREQ, 0.1 + r(z) * 0.4); m.put(VoiceStudioKeys.P_FREQ_RAMP, -0.1 + r(z) * 0.4); } else { m.put(VoiceStudioKeys.P_BASE_FREQ, 0.2 + r(z) * 0.7); m.put(VoiceStudioKeys.P_FREQ_RAMP, -0.2 - r(z) * 0.2); }
                m.put(VoiceStudioKeys.P_BASE_FREQ, Math.pow((Double) m.get(VoiceStudioKeys.P_BASE_FREQ), 2));
                if (rn(z, 4) == 0) m.put(VoiceStudioKeys.P_FREQ_RAMP, 0.0);
                if (rn(z, 2) == 0) m.put(VoiceStudioKeys.P_REPEAT_SPEED, 0.3 + r(z) * 0.5);
                m.put(VoiceStudioKeys.P_ENV_ATTACK, 0.0); m.put(VoiceStudioKeys.P_ENV_SUSTAIN, 0.1 + r(z) * 0.3); m.put(VoiceStudioKeys.P_ENV_DECAY, r(z) * 0.5);
                if (rn(z, 1) == 0) { m.put(VoiceStudioKeys.P_PHA_OFFSET, -0.3 + r(z) * 0.9); m.put(VoiceStudioKeys.P_PHA_RAMP, -r(z) * 0.3); }
                m.put(VoiceStudioKeys.P_ENV_PUNCH, 0.2 + r(z) * 0.6);
                if (rn(z, 1) == 1) { m.put(VoiceStudioKeys.P_VIB_STRENGTH, r(z) * 0.7); m.put(VoiceStudioKeys.P_VIB_SPEED, r(z) * 0.6); }
                if (rn(z, 2) == 0) { m.put(VoiceStudioKeys.P_ARP_SPEED, 0.6 + r(z) * 0.3); m.put(VoiceStudioKeys.P_ARP_MOD, 0.8 - r(z) * 1.6); }
                break;
            }
            case "powerup": {
                if (rn(z, 1) == 1) m.put(VoiceStudioKeys.WAVE_TYPE, 1); else m.put(VoiceStudioKeys.P_DUTY, r(z) * 0.6);
                if (rn(z, 1) == 1) { m.put(VoiceStudioKeys.P_BASE_FREQ, 0.2 + r(z) * 0.3); m.put(VoiceStudioKeys.P_FREQ_RAMP, 0.1 + r(z) * 0.4); m.put(VoiceStudioKeys.P_REPEAT_SPEED, 0.4 + r(z) * 0.4); }
                else { m.put(VoiceStudioKeys.P_BASE_FREQ, 0.2 + r(z) * 0.3); m.put(VoiceStudioKeys.P_FREQ_RAMP, 0.05 + r(z) * 0.2); if (rn(z, 1) == 1) { m.put(VoiceStudioKeys.P_VIB_STRENGTH, r(z) * 0.7); m.put(VoiceStudioKeys.P_VIB_SPEED, r(z) * 0.6); } }
                m.put(VoiceStudioKeys.P_ENV_ATTACK, 0.0); m.put(VoiceStudioKeys.P_ENV_SUSTAIN, r(z) * 0.4); m.put(VoiceStudioKeys.P_ENV_DECAY, 0.1 + r(z) * 0.4);
                break;
            }
            case "hit": {
                int wt = rn(z, 2);
                m.put(VoiceStudioKeys.WAVE_TYPE, wt == 2 ? 3 : wt);
                if ((Integer) m.get(VoiceStudioKeys.WAVE_TYPE) == 0) m.put(VoiceStudioKeys.P_DUTY, r(z) * 0.6);
                m.put(VoiceStudioKeys.P_BASE_FREQ, 0.2 + r(z) * 0.6); m.put(VoiceStudioKeys.P_FREQ_RAMP, -0.3 - r(z) * 0.4);
                m.put(VoiceStudioKeys.P_ENV_ATTACK, 0.0); m.put(VoiceStudioKeys.P_ENV_SUSTAIN, r(z) * 0.1); m.put(VoiceStudioKeys.P_ENV_DECAY, 0.1 + r(z) * 0.2);
                if (rn(z, 1) == 1) m.put(VoiceStudioKeys.P_HPF_FREQ, r(z) * 0.3);
                break;
            }
            case "jump": {
                m.put(VoiceStudioKeys.WAVE_TYPE, 0); m.put(VoiceStudioKeys.P_DUTY, r(z) * 0.6); m.put(VoiceStudioKeys.P_BASE_FREQ, 0.3 + r(z) * 0.3); m.put(VoiceStudioKeys.P_FREQ_RAMP, 0.1 + r(z) * 0.2);
                m.put(VoiceStudioKeys.P_ENV_ATTACK, 0.0); m.put(VoiceStudioKeys.P_ENV_SUSTAIN, 0.1 + r(z) * 0.3); m.put(VoiceStudioKeys.P_ENV_DECAY, 0.1 + r(z) * 0.2);
                if (rn(z, 1) == 1) m.put(VoiceStudioKeys.P_HPF_FREQ, r(z) * 0.3);
                if (rn(z, 1) == 1) m.put(VoiceStudioKeys.P_LPF_FREQ, 1 - r(z) * 0.6);
                break;
            }
            default: {   // blip
                m.put(VoiceStudioKeys.WAVE_TYPE, rn(z, 1)); if ((Integer) m.get(VoiceStudioKeys.WAVE_TYPE) == 0) m.put(VoiceStudioKeys.P_DUTY, r(z) * 0.6);
                m.put(VoiceStudioKeys.P_BASE_FREQ, 0.2 + r(z) * 0.4); m.put(VoiceStudioKeys.P_ENV_ATTACK, 0.0); m.put(VoiceStudioKeys.P_ENV_SUSTAIN, 0.1 + r(z) * 0.1); m.put(VoiceStudioKeys.P_ENV_DECAY, r(z) * 0.2); m.put(VoiceStudioKeys.P_HPF_FREQ, 0.1);
            }
        }
        return m;
    }
}
