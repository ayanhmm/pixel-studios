package pixelstudios.addons.voicestudio.render;

import pixelstudios.addons.voicestudio.api.VoiceStudioKeys;
import pixelstudios.addons.voicestudio.dao.StudioFiles;
import pixelstudios.addons.voicestudio.validation.BackingValidator;
import pixelstudios.addons.voicestudio.validation.Values;
import pixelstudios.catalog.AudioRhythm;
import pixelstudios.util.Keys;
import pixelstudios.util.Probe;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * (2026-12-30, owner) A voice and its backing music as one song. The voice keeps its place on the beat: it starts where in the
 * song its take was recorded ({@code backing_at}), plus the part trimmed from its start, plus the nudge; so its speed stays at 1×
 * and silence at its start isn't cut (either would slide it off the beat). The song starts where the music was started from and
 * ends two seconds after the voice, fading out.
 */
public final class BackingMix {
    private BackingMix() {}

    static final double TAIL = 2;
    /** ffmpeg's limiter holds the sound back by its attack (5 ms): the voice went through one already, and the song goes through one. */
    static final double LIMITER = 0.005;

    /** The plan with its one take set so it keeps its place: speed 1, no silence cut at the start, no gap after. */
    public static Map<String, Object> steady(Map<String, Object> plan) {
        Map<String, Object> take = new LinkedHashMap<>(BackingValidator.savedTake(plan));
        Map<String, Object> voice = new LinkedHashMap<>(Util.map(take.get(Keys.VOICE))), clean = new LinkedHashMap<>(Util.map(take.get(Keys.CLEAN)));
        voice.put("speed", 1);
        clean.put(VoiceStudioKeys.TRIM_SILENCE, false);
        take.put(Keys.VOICE, voice);
        take.put(Keys.CLEAN, clean);
        take.remove("gap");
        Map<String, Object> out = new LinkedHashMap<>(plan);
        out.put(Keys.PIECES, List.of(take));
        return out;
    }

    /** Seconds from the song's start to the voice's start (below 0: the voice starts before the part of the music kept). */
    public static double voiceAt(Map<String, Object> plan, Map<String, Object> backing) {
        Map<String, Object> take = BackingValidator.savedTake(plan);
        double at = Util.num(take, VoiceStudioKeys.BACKING_AT) + Values.num(take, "from", 0, 600, 0) + Util.num(backing, VoiceStudioKeys.NUDGE) / 1000.0;
        return at - Util.num(backing, Keys.FROM);
    }

    /** The voice (already made) and the music mixed into a new stereo WAV, 48 kHz, peaks at -1 dB at most. The voice file is removed. */
    public static Path mix(Path voice, double at, Map<String, Object> backing) throws IOException, InterruptedException {
        try {
            Path music = StudioFiles.pieceFile(Util.obj(Keys.AUDIO, Util.str(backing, Keys.AUDIO)));
            at -= LIMITER;
            double from = Util.num(backing, Keys.FROM), len = Math.max(0.5, Probe.duration(voice) + at + TAIL), vol = Util.num(backing, Keys.VOLUME) / 100.0;
            String place = at >= 0 ? String.format(Locale.ROOT, "adelay=%d:all=1", Math.round(at * 1000)) : "atrim=start=" + Values.fmt(-at) + ",asetpts=PTS-STARTPTS";
            String f = String.format(Locale.ROOT, "[0:a]aformat=sample_rates=48000:channel_layouts=stereo,atrim=start=%s,asetpts=PTS-STARTPTS,volume=%s[m];"
                    + "[1:a]aformat=sample_rates=48000:channel_layouts=stereo,%s[v];[m][v]amix=inputs=2:duration=longest:normalize=0,atrim=end=%s,"
                    + "afade=t=out:st=%s:d=%s,alimiter=limit=0.891:level=false,atrim=start=%s,asetpts=PTS-STARTPTS[out]",
                    Values.fmt(from), Values.fmt(vol), place, Values.fmt(len), Values.fmt(Math.max(0, len - TAIL)), Values.fmt(Math.min(TAIL, len)), Values.fmt(LIMITER));
            Path out = StudioFiles.dir().resolve("render-" + Util.hex(6) + ".wav");
            List<String> a = new ArrayList<>(List.of("-i", music.toString(), "-i", voice.toString(), "-filter_complex", f, "-map", "[out]", "-ac", "2", "-ar", "48000", "-c:a", "pcm_s16le", out.toString()));
            Ffmpeg.run(a);
            return out;
        } finally { Files.deleteIfExists(voice); }
    }

    /** The song's rhythm: the music's, its first beat moved to where the song starts; null when the music has none. */
    public static Map<String, Object> rhythm(Map<String, Object> musicAudio, double from) {
        if (musicAudio == null || !(musicAudio.get(Keys.RHYTHM) instanceof Map<?, ?> r0)) return null;
        Map<String, Object> r = Util.map(r0);
        double beat = 60.0 / Util.num(r, AudioRhythm.TEMPO), first = Util.num(r, AudioRhythm.FIRST) - from;
        first = ((first % beat) + beat) % beat;
        return AudioRhythm.clean(Util.obj(AudioRhythm.TEMPO, Util.num(r, AudioRhythm.TEMPO), AudioRhythm.FIRST, first, AudioRhythm.BAR, r.get(AudioRhythm.BAR)));
    }

    /** Each word's times moved by shift seconds (the voice's place in the song), none before 0. */
    public static List<Object> shift(List<Object> words, double shift) {
        if (words == null) return null;
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> w : Util.maps(words)) {
            Map<String, Object> y = new LinkedHashMap<>(w);
            y.put(Keys.START, Util.round3(Math.max(0, Util.num(w, Keys.START) + shift)));
            y.put(Keys.END, Util.round3(Math.max(0, Util.num(w, Keys.END) + shift)));
            out.add(y);
        }
        return out;
    }
}
