package pixelstudios.addons.voicestudio.synth;

import pixelstudios.addons.voicestudio.dao.StudioFiles;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Path;
import pixelstudios.addons.voicestudio.api.VoiceStudioKeys;
import java.util.Random;
import java.util.Map;

/** The retro sound synthesiser itself. */
public final class SfxrSynth {
    private SfxrSynth() {}

    private static final int OUT = 48000, NATIVE = 44100;

    private static double v(Map<String, Object> m, String k) { return ((Number) m.get(k)).doubleValue(); }
    /** The sound as float samples at 44.1 kHz (at most about 7 seconds), peak 1. */
    static float[] synth(Map<String, Object> ps) {
        int wave = ((Number) ps.get(VoiceStudioKeys.WAVE_TYPE)).intValue();
        Random noiseRnd = new Random(12345);
        double[] noise = new double[32];
        for (int i = 0; i < 32; i++) noise[i] = noiseRnd.nextDouble() * 2 - 1;
        double[] phaserBuf = new double[1024];
        int phaserPos = 0;
        double period = 0, periodMax = 0, periodMult = 0, periodMultSlide, dutyCycle, dutyCycleSlide, arpMult, vibPhase = 0;
        int arpTime = 0, elapsedRepeat = 0;
        boolean enableCut = false, finished = false;
        // the parts that never repeat
        double fltw = Math.pow(v(ps, "p_lpf_freq"), 3) * 0.1;
        boolean lowpass = v(ps, "p_lpf_freq") != 1;
        double fltwD = 1 + v(ps, "p_lpf_ramp") * 0.0001;
        double fltdmp = Math.min(0.8, 5 / (1 + Math.pow(v(ps, "p_lpf_resonance"), 2) * 20) * (0.01 + fltw));
        double flthp = Math.pow(v(ps, "p_hpf_freq"), 2) * 0.1, flthpD = 1 + v(ps, "p_hpf_ramp") * 0.0003;
        double vibSpeed = Math.pow(v(ps, "p_vib_speed"), 2) * 0.01, vibAmp = v(ps, "p_vib_strength") * 0.5;
        int len0 = (int) Math.floor(v(ps, "p_env_attack") * v(ps, "p_env_attack") * 100000), len1 = (int) Math.floor(v(ps, "p_env_sustain") * v(ps, "p_env_sustain") * 100000),
            len2 = (int) Math.floor(v(ps, "p_env_decay") * v(ps, "p_env_decay") * 100000 + 10);
        double punch = v(ps, "p_env_punch");
        double phaserOffset = Math.pow(v(ps, "p_pha_offset"), 2) * 1020, phaserDelta = Math.pow(v(ps, "p_pha_ramp"), 2);
        if (v(ps, "p_pha_offset") < 0) phaserOffset = -phaserOffset;
        if (v(ps, "p_pha_ramp") < 0) phaserDelta = -phaserDelta;
        int phaserInt = (int) Math.floor(Math.abs(phaserOffset));
        int repeatLimit = v(ps, "p_repeat_speed") == 0 ? 0 : (int) Math.floor(Math.pow(1 - v(ps, "p_repeat_speed"), 2) * 20000 + 32);
        double dutyParam = v(ps, "p_duty"), dutyRamp = v(ps, "p_duty_ramp");
        double fltp = 0, fltdp = 0, fltphp = 0;
        int phase = 0, stage = 0, elapsedEnv = 0;
        int[] lens = {len0, len1, len2};
        int envLen = len0;
        double envVol = 0;
        boolean init = true;
        int max = (len0 + len1 + len2 + 200) ;
        float[] out = new float[max];
        int n = 0;
        periodMultSlide = -Math.pow(v(ps, "p_freq_dramp"), 3) * 0.000001;
        dutyCycle = 0.5 - dutyParam * 0.5;
        dutyCycleSlide = -dutyRamp * 0.00005;
        arpMult = 1;
        while (!finished && n < max) {
            if (init || (repeatLimit != 0 && elapsedRepeat >= repeatLimit)) {   // initForRepeat
                init = false;
                elapsedRepeat = 0;
                period = 100 / (v(ps, "p_base_freq") * v(ps, "p_base_freq") + 0.001);
                periodMax = 100 / (v(ps, "p_freq_limit") * v(ps, "p_freq_limit") + 0.001);
                enableCut = v(ps, "p_freq_limit") > 0;
                periodMult = 1 - Math.pow(v(ps, "p_freq_ramp"), 3) * 0.01;
                periodMultSlide = -Math.pow(v(ps, "p_freq_dramp"), 3) * 0.000001;
                dutyCycle = 0.5 - dutyParam * 0.5;
                dutyCycleSlide = -dutyRamp * 0.00005;
                arpMult = v(ps, "p_arp_mod") >= 0 ? 1 - Math.pow(v(ps, "p_arp_mod"), 2) * 0.9 : 1 + Math.pow(v(ps, "p_arp_mod"), 2) * 10;
                arpTime = (int) Math.floor(Math.pow(1 - v(ps, "p_arp_speed"), 2) * 20000 + 32);
                if (v(ps, "p_arp_speed") == 1) arpTime = 0;
            }
            elapsedRepeat++;
            if (arpTime != 0 && elapsedRepeat >= arpTime) { arpTime = 0; period *= arpMult; }
            periodMult += periodMultSlide;
            period *= periodMult;
            if (period > periodMax) { period = periodMax; if (enableCut) finished = true; }
            double pt = period;
            if (vibAmp > 0) { vibPhase += vibSpeed; pt = period * (1 + Math.sin(vibPhase) * vibAmp); }
            int ptI = Math.max(8, (int) Math.floor(pt));
            if (wave == 0) { dutyCycle += dutyCycleSlide; dutyCycle = Math.max(0, Math.min(0.5, dutyCycle)); }
            if (++elapsedEnv > envLen) {
                elapsedEnv = 0;
                stage++;
                if (stage > 2) { finished = true; stage = 3; } else envLen = lens[stage];
            }
            switch (stage) {
                case 0: envVol = len0 == 0 ? 1 : (double) elapsedEnv / len0; break;
                case 1: envVol = 1 + (1 - (double) elapsedEnv / Math.max(1, len1)) * 2 * punch; break;
                case 2: envVol = 1 - (double) elapsedEnv / Math.max(1, len2); break;
                default: envVol = 0;
            }
            phaserOffset += phaserDelta;
            phaserInt = (int) Math.floor(phaserOffset);
            if (phaserInt < 0) phaserInt = -phaserInt; else if (phaserInt > 1023) phaserInt = 1023;
            if (flthpD != 0) { flthp *= flthpD; flthp = Math.max(0.00001, Math.min(0.1, flthp)); }
            double sample = 0;
            for (int si = 0; si < 8; si++) {
                double sub;
                phase++;
                if (phase >= ptI) { phase %= ptI; if (wave == 3) for (int i = 0; i < 32; i++) noise[i] = noiseRnd.nextDouble() * 2 - 1; }
                double fp = (double) phase / ptI;
                switch (wave) {
                    case 0: sub = fp < dutyCycle ? 0.5 : -0.5; break;
                    case 1: sub = 1 - fp * 2; break;
                    case 2: sub = Math.sin(fp * 2 * Math.PI); break;
                    default: sub = noise[(int) Math.floor(phase * 32.0 / ptI) % 32];
                }
                double pp = fltp;
                fltw *= fltwD; fltw = Math.max(0, Math.min(0.1, fltw));
                if (lowpass) { fltdp += (sub - fltp) * fltw; fltdp -= fltdp * fltdmp; } else { fltp = sub; fltdp = 0; }
                fltp += fltdp;
                fltphp += fltp - pp; fltphp -= fltphp * flthp;
                sub = fltphp;
                phaserBuf[phaserPos & 1023] = sub;
                sub += phaserBuf[(phaserPos - phaserInt + 1024) & 1023];
                phaserPos = (phaserPos + 1) & 1023;
                sample += sub * envVol;
            }
            out[n++] = (float) (sample / 8);
        }
        return java.util.Arrays.copyOf(out, Math.max(n, 1));
    }

    // ------------------------------------------------------------ the synth (sfxr's, at 44.1 kHz with 8x oversampling)

    /** The sound rendered into a new 48 kHz mono WAV in the studio's working folder (16 bit, its peak at -3 dB). */
    public static Path render(Map<String, Object> ps) throws IOException {
        float[] x = synth(ps);
        int outLen = (int) Math.round((double) x.length * OUT / NATIVE) + 240;   // a short quiet tail
        float[] y = new float[outLen];
        for (int i = 0; i < outLen; i++) {   // 44.1 → 48 kHz, linear
            double pos = i * (double) NATIVE / OUT;
            int a = (int) pos;
            if (a >= x.length - 1) { y[i] = a < x.length ? x[a] : 0; continue; }
            double f = pos - a;
            y[i] = (float) (x[a] + (x[a + 1] - x[a]) * f);
        }
        double peak = 0;
        for (float s : y) peak = Math.max(peak, Math.abs(s));
        double k = peak > 1e-6 ? 0.708 / peak : 0, fin = 0.001 * OUT, fout = Math.min(0.02, outLen / (double) OUT * 0.2) * OUT;
        ByteBuffer bb = ByteBuffer.allocate(44 + y.length * 2).order(ByteOrder.LITTLE_ENDIAN);
        bb.put("RIFF".getBytes()).putInt(36 + y.length * 2).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1).putInt(OUT).putInt(OUT * 2).putShort((short) 2).putShort((short) 16)
                .put("data".getBytes()).putInt(y.length * 2);
        for (int i = 0; i < y.length; i++) {
            double g = Math.min(1, i / fin) * Math.min(1, (y.length - i) / fout);
            bb.putShort((short) Math.round(Math.max(-1, Math.min(1, y[i] * k * g)) * 32767));
        }
        return StudioFiles.writeRender(bb.array());
    }
}
