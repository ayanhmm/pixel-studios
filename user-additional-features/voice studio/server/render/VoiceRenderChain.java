package pixelstudios.addons.voicestudio.render;

import pixelstudios.addons.voicestudio.api.VoiceStudioKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Probe;
import pixelstudios.addons.voicestudio.api.VoiceLimits;
import pixelstudios.addons.voicestudio.dao.StudioFiles;
import pixelstudios.addons.voicestudio.validation.BackingValidator;
import pixelstudios.addons.voicestudio.validation.Values;
import pixelstudios.voices.VoiceEffects;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The ffmpeg filters a voice is made with. */
public final class VoiceRenderChain {
    /** The plan rendered into a new WAV (48 kHz mono, peaks at -1 dB at most); (2026-12-30) with backing music saved with the
     *  voice, the song (stereo, the voice on its beat). A plan with no backing is made exactly as before. */
    public static Path render(Map<String, Object> plan) throws IOException, InterruptedException {
        Map<String, Object> backing = BackingValidator.backing(plan);
        if (backing == null || !Util.truthy(backing, VoiceStudioKeys.SAVE)) return renderVoice(plan);
        Map<String, Object> steady = BackingMix.steady(plan);
        return BackingMix.mix(renderVoice(steady), BackingMix.voiceAt(steady, backing), backing);
    }

    /** The voice alone (any backing music left out). */
    public static Path renderVoice(Map<String, Object> plan) throws IOException, InterruptedException {
        List<Map<String, Object>> pieces = Util.maps(plan.get(Keys.PIECES));
        if (pieces.isEmpty() || pieces.size() > VoiceLimits.MAX_PIECES) throw new IllegalArgumentException("A voice needs 1 to " + VoiceLimits.MAX_PIECES + " pieces.");
        Map<String, Object> clean0 = Util.map(plan.get(Keys.CLEAN)), voice0 = Util.map(plan.get(Keys.VOICE)), fin = Util.map(plan.get(VoiceStudioKeys.FINISH));
        List<Map<String, Object>> sfx = Util.maps(plan.get(Keys.SFX));
        if (sfx.size() > VoiceLimits.MAX_SFX) throw new IllegalArgumentException("At most " + VoiceLimits.MAX_SFX + " sound effects.");
        Files.createDirectories(StudioFiles.dir());
        // 1: the pieces joined, each trimmed, at its volume, with its gap after
        List<Path> temps = new ArrayList<>();   // autotuned takes, gone once the voice is made
        try {
        List<String> args = new ArrayList<>();
        StringBuilder f = new StringBuilder();
        int i = 0;
        for (Map<String, Object> x : pieces) {
            Path file = StudioFiles.pieceFile(x);
            double from = Values.num(x, "from", 0, VoiceLimits.MAX_SECONDS, 0), to = Values.num(x, "to", 0, VoiceLimits.MAX_SECONDS, 0), gap = Values.num(x, "gap", 0, 10, 0), vol = Values.num(x, "volume", 0, 300, 100);
            if (to > 0 && to <= from) throw new IllegalArgumentException("A piece ends before it starts.");
            Map<String, Object> cl = x.get(Keys.CLEAN) instanceof Map ? Util.map(x.get(Keys.CLEAN)) : clean0, vo = x.get(Keys.VOICE) instanceof Map ? Util.map(x.get(Keys.VOICE)) : voice0;
            String tune = Values.pick(vo, "autotune", VoiceEffects.AUTOTUNE);
            if (!tune.equals("off")) {   // (2026-12-02) autotuned: trimmed and cleaned first, tuned, then the rest of its voice
                Path tuned = Autotune.tune(file, String.format(Locale.ROOT, "aformat=sample_rates=48000:channel_layouts=mono,atrim=start=%s%s,asetpts=PTS-STARTPTS,volume=%s%s",
                        Values.fmt(from), to > 0 ? ":end=" + Values.fmt(to) : "", Values.fmt(vol / 100), cleanFirst(cl).isEmpty() ? "" : "," + String.join(",", cleanFirst(cl))),
                        tune.equals("hard"), Values.pick(vo, "key", VoiceEffects.KEYS), Values.pick(vo, "scale", VoiceEffects.SCALE), Util.str(x, Keys.NAME));
                temps.add(tuned);
                List<String> rest = character(cl, vo);
                args.addAll(List.of("-i", tuned.toString()));
                f.append(String.format(Locale.ROOT, "[%d:a]aformat=sample_rates=48000:channel_layouts=mono%s%s[p%d];", i, rest.isEmpty() ? "" : "," + String.join(",", rest), gap > 0 ? ",apad=pad_dur=" + Values.fmt(gap) : "", i));
                i++;
                continue;
            }
            args.addAll(List.of("-i", file.toString()));
            List<String> own = chain(cl, vo);
            f.append(String.format(Locale.ROOT, "[%d:a]aformat=sample_rates=48000:channel_layouts=mono,atrim=start=%s%s,asetpts=PTS-STARTPTS,volume=%s%s%s[p%d];",
                    i, Values.fmt(from), to > 0 ? ":end=" + Values.fmt(to) : "", Values.fmt(vol / 100), own.isEmpty() ? "" : "," + String.join(",", own), gap > 0 ? ",apad=pad_dur=" + Values.fmt(gap) : "", i));
            i++;
        }
        for (int k = 0; k < i; k++) f.append("[p").append(k).append("]");
        f.append("concat=n=").append(i).append(":v=0:a=1[j]");
        double gain = Values.num(fin, "gain", -12, 12, 0);
        String eq = plan.get(VoiceStudioKeys.EQ) == null || "".equals(plan.get(VoiceStudioKeys.EQ)) ? "" : EqualiserFilters.text(EqualiserFilters.find(plan.get(VoiceStudioKeys.EQ)));   // (2026-12-18) the equaliser, on the whole voice
        f.append(";[j]").append(eq.isEmpty() ? "" : eq + ",").append(gain == 0 ? "anull" : "volume=" + Values.fmt(gain) + "dB").append("[v]");
        Path voiced = StudioFiles.dir().resolve("render-" + Util.hex(6) + ".wav");
        List<String> a1 = new ArrayList<>(args);
        a1.addAll(List.of("-filter_complex", f.toString(), "-map", "[v]", "-ac", "1", "-ar", "48000", "-c:a", "pcm_s16le", voiced.toString()));
        Ffmpeg.run(a1);
        return finish(voiced, fin, sfx);
        } finally {
            for (Path t : temps) Files.deleteIfExists(t);
        }
    }

    /** One take's cleaning, then its voice's character, as ffmpeg filters (empty: as recorded). */
    static List<String> chain(Map<String, Object> clean, Map<String, Object> voice) {
        List<String> chain = new ArrayList<>(cleanFirst(clean));
        chain.addAll(character(clean, voice));
        return chain;
    }

    /** The cleaning that comes before any change to the voice: silence, rumble, noise, gate, de-ess. */
    static List<String> cleanFirst(Map<String, Object> clean) {
        List<String> chain = new ArrayList<>();
        if (Util.truthy(clean, VoiceStudioKeys.TRIM_SILENCE)) chain.add("silenceremove=start_periods=1:start_threshold=-45dB:start_silence=0.15,areverse,silenceremove=start_periods=1:start_threshold=-45dB:start_silence=0.25,areverse");
        if (Util.truthy(clean, VoiceStudioKeys.RUMBLE)) chain.add("highpass=f=80");
        switch (Values.pick(clean, "denoise", VoiceEffects.DENOISE)) {
            case "light" -> chain.add("afftdn=nr=12:nf=-40");
            case "strong" -> chain.add("afftdn=nr=24:nf=-35");
            default -> { }
        }
        if (Util.truthy(clean, VoiceStudioKeys.GATE)) chain.add("agate=threshold=0.015:ratio=3:attack=5:release=150");
        if (Util.truthy(clean, VoiceStudioKeys.DEESS)) chain.add("deesser=i=0.5");
        return chain;
    }

    /** The voice's character (pitch, speed, tone, look, evenness, echo, level), after the cleaning and any autotune. */
    static List<String> character(Map<String, Object> clean, Map<String, Object> voice) {
        List<String> chain = new ArrayList<>();
        double pitch = Values.num(voice, "pitch", VoiceEffects.PITCH.lo(), VoiceEffects.PITCH.hi(), 0), speed = Values.num(voice, "speed", VoiceEffects.SPEED.lo(), VoiceEffects.SPEED.hi(), 1);
        if (pitch != 0 || speed != 1) chain.add(String.format(Locale.ROOT, "rubberband=pitch=%.5f:tempo=%.4f:formant=preserved", Math.pow(2, pitch / 12), speed));
        double bass = Values.num(voice, "bass", VoiceEffects.BASS.lo(), VoiceEffects.BASS.hi(), 0), treble = Values.num(voice, "treble", VoiceEffects.TREBLE.lo(), VoiceEffects.TREBLE.hi(), 0);
        if (bass != 0) chain.add("bass=g=" + Values.fmt(bass) + ":f=120");
        if (treble != 0) chain.add("treble=g=" + Values.fmt(treble) + ":f=4000");
        switch (Values.pick(voice, "look", VoiceEffects.LOOK)) {
            case "radio" -> chain.add("highpass=f=250,lowpass=f=4000,acompressor=threshold=-20dB:ratio=4:makeup=3");
            case "telephone" -> chain.add("highpass=f=500,lowpass=f=2800,acompressor=threshold=-22dB:ratio=6:makeup=4");
            case "robot" -> chain.add("afftfilt=real='hypot(re,im)*sin(0)':imag='hypot(re,im)*cos(0)':win_size=512:overlap=0.75,volume=9dB");   // (2026-12-25) it came out about 10 dB quieter than the voice
            default -> { }
        }
        if (Util.truthy(clean, VoiceStudioKeys.COMPRESS)) chain.add("acompressor=threshold=-18dB:ratio=3:attack=10:release=150:makeup=2");
        switch (Values.pick(voice, "echo", VoiceEffects.ECHO)) {
            case "room" -> chain.add("aecho=0.8:0.6:40:0.25");
            case "hall" -> chain.add("aecho=0.8:0.7:90|180:0.3|0.2");
            case "cave" -> chain.add("aecho=0.8:0.8:300|600:0.35|0.25");
            default -> { }
        }
        if (Util.truthy(clean, VoiceStudioKeys.NORMALIZE)) chain.add("loudnorm=I=-16:TP=-1.5:LRA=11,aresample=48000");
        return chain;
    }

    /** Fades (they need its length), sound effects at their moments, and a limiter at -1 dB. */
    static Path finish(Path voiced, Map<String, Object> fin, List<Map<String, Object>> sfx) throws IOException, InterruptedException {
        double dur = Probe.duration(voiced);
        if (dur <= 0) { Files.deleteIfExists(voiced); throw new IOException("the voice came out empty (all of it trimmed or cut as silence?)"); }
        // 3: fades (they need its length), sound effects at their moments, and a limiter at -1 dB
        double fi = Values.num(fin, "fade_in", 0, 5, 0), fo = Values.num(fin, "fade_out", 0, 5, 0);
        List<String> a2 = new ArrayList<>(List.of("-i", voiced.toString()));
        StringBuilder g = new StringBuilder("[0:a]anull");
        if (fi > 0) g.append(",afade=t=in:d=").append(Values.fmt(Math.min(fi, dur)));
        if (fo > 0) g.append(String.format(Locale.ROOT, ",afade=t=out:st=%.3f:d=%s", Math.max(0, dur - fo), Values.fmt(Math.min(fo, dur))));
        g.append("[m0];");
        int k = 1;
        for (Map<String, Object> s : sfx) {
            Path file = StudioFiles.pieceFile(Util.obj(Keys.AUDIO, Util.str(s, Keys.AUDIO)));
            double at = Values.num(s, "at", 0, VoiceLimits.MAX_SECONDS, 0), vol = Values.num(s, "volume", 0, 300, 100);
            a2.addAll(List.of("-i", file.toString()));
            long ms = Math.round(at * 1000);
            g.append(String.format(Locale.ROOT, "[%d:a]aformat=sample_rates=48000:channel_layouts=mono,volume=%s,adelay=%d:all=1[s%d];", k, Values.fmt(vol / 100), ms, k));
            k++;
        }
        for (int n = 0; n < k; n++) g.append(n == 0 ? "[m0]" : "[s" + n + "]");
        g.append(k > 1 ? "amix=inputs=" + k + ":duration=first:normalize=0," : "").append("alimiter=limit=0.891:level=false[out]");
        Path out = StudioFiles.dir().resolve("render-" + Util.hex(6) + ".wav");
        a2.addAll(List.of("-filter_complex", g.toString(), "-map", "[out]", "-ac", "1", "-ar", "48000", "-c:a", "pcm_s16le", out.toString()));
        try { Ffmpeg.run(a2); } finally { Files.deleteIfExists(voiced); }
        return out;
    }
}
