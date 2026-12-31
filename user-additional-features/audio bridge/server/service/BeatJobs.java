package pixelstudios.addons.audiobridge.service;

import pixelstudios.addons.audiobridge.api.AudioBridgeKeys;
import pixelstudios.addons.audiobridge.beats.BeatFinder;
import pixelstudios.addons.audiobridge.beats.OnsetStrength;
import pixelstudios.addons.audiobridge.beats.SongStream;
import pixelstudios.addons.audiobridge.dao.BeatStore;
import pixelstudios.catalog.AudioRhythm;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Finding a song's beats, one song at a time, in the background: its progress, Cancel, and the beats kept when it's done.
 * A sound that already knows its rhythm (a music bed, a song saved over backing music) needs no listening: its beats are
 * laid out from the rhythm at once.
 */
public final class BeatJobs {
    private final Map<String, Object> job = new LinkedHashMap<>(Map.of(AudioBridgeKeys.STATE, AudioBridgeKeys.IDLE));
    private volatile boolean stop;

    /** The job as it stands: {state, audio?, progress?, error?, say?}. */
    public synchronized Map<String, Object> job() { return new LinkedHashMap<>(job); }

    /** Why this sound's beats can't be found, or null. */
    public static String refusal(Map<String, Object> a) {
        if (a == null) return "No such sound.";
        String kind = Util.str(a, Keys.KIND);
        if (!kind.isEmpty() && !"music".equals(kind)) return "Beats are found for music only: set the sound's Kind to Music first.";
        double d = Util.num(a, Keys.DURATION);
        if (d > AudioBridgeKeys.LONGEST) return String.format(Locale.ROOT, "Songs up to 10 minutes long can have their beats found, and this one is %d:%02d.", (int) d / 60, (int) d % 60);
        return null;
    }

    /** Starts finding the beats of sound {@code id}: the kept beats at once when it has a rhythm, else the job's state. */
    public synchronized Map<String, Object> start(String id, int bar) {
        Map<String, Object> a = Store.AUDIO.get(id);
        if (AudioBridgeKeys.WORKING.equals(job.get(AudioBridgeKeys.STATE))) return null;
        Map<String, Object> rhythm = Util.map(a.get(Keys.RHYTHM));
        if (!rhythm.isEmpty()) {
            Map<String, Object> clean = AudioRhythm.clean(rhythm);
            BeatFinder.Beats b = BeatFinder.fromRhythm(Util.num(clean, AudioRhythm.TEMPO), Util.num(clean, AudioRhythm.FIRST),
                    rhythm.containsKey(AudioRhythm.BAR) ? (int) Util.num(clean, AudioRhythm.BAR) : bar, Util.num(a, Keys.DURATION));
            Map<String, Object> kept = keep(id, b, AudioBridgeKeys.RHYTHM);
            set(AudioBridgeKeys.DONE, id, 1, null, kept);
            return job();
        }
        Path file = Bin.ud(Util.str(a, Keys.FILE));
        if (file == null || !Files.isRegularFile(file)) return Util.obj(AudioBridgeKeys.ERROR, "This sound's file is missing.");
        stop = false;
        set(AudioBridgeKeys.WORKING, id, 0, null, null);
        double length = Math.max(1, Util.num(a, Keys.DURATION));
        Util.daemon(() -> run(id, file, length, bar));
        return job();
    }

    /** Asks the job to stop. */
    public synchronized Map<String, Object> cancel() {
        if (AudioBridgeKeys.WORKING.equals(job.get(AudioBridgeKeys.STATE))) stop = true;
        return job();
    }

    private void run(String id, Path file, double length, int bar) {
        OnsetStrength heard = new OnsetStrength();
        try {
            SongStream.listen(file, heard, s -> progress(Math.min(0.99, s / length)), () -> stop);
            BeatFinder.Beats b = BeatFinder.find(heard.flux(), heard.low(), heard.loudness(), bar);
            if (b == null) set(AudioBridgeKeys.DONE, id, 1, AudioBridgeKeys.SAY_NONE, null);
            else set(AudioBridgeKeys.DONE, id, 1, null, keep(id, b, AudioBridgeKeys.FOUND));
        } catch (SongStream.Cancelled e) {
            set(AudioBridgeKeys.CANCELLED, id, 0, null, null);
        } catch (Exception e) {
            set(AudioBridgeKeys.FAILED, id, 0, "Couldn't listen to this sound: " + Util.cut(String.valueOf(e.getMessage()), 200), null);
        }
    }

    private synchronized void progress(double p) { job.put(AudioBridgeKeys.PROGRESS, Util.round2(p)); }

    private synchronized void set(String state, String id, double progress, String error, Map<String, Object> beats) {
        job.clear();
        job.put(AudioBridgeKeys.STATE, state);
        job.put(AudioBridgeKeys.AUDIO, id);
        job.put(AudioBridgeKeys.PROGRESS, progress);
        if (error != null) job.put(AudioBridgeKeys.ERROR, error);
        if (beats != null) job.put(AudioBridgeKeys.BEATS, beats);
    }

    /** Keeps the beats found for a sound and returns them as kept. */
    public static Map<String, Object> keep(String id, BeatFinder.Beats b, String source) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(AudioBridgeKeys.AUDIO, id);
        out.put(AudioBridgeKeys.TEMPO, b.tempo());
        out.put(AudioBridgeKeys.BAR, (long) b.bar());
        out.put(AudioBridgeKeys.BEATS, java.util.Arrays.stream(b.beats()).boxed().map(x -> (Object) x).toList());
        out.put(AudioBridgeKeys.STRONG, java.util.Arrays.stream(b.strong()).boxed().map(x -> (Object) x).toList());
        out.put(AudioBridgeKeys.CONFIDENCE, b.clear() ? AudioBridgeKeys.CLEAR : AudioBridgeKeys.CHECK);
        out.put(AudioBridgeKeys.SOURCE, source);
        out.put(AudioBridgeKeys.MADE, Util.stamp());
        BeatStore.write(id, out);
        return withSay(out);
    }

    /** Beats as the page gets them: with their confidence in plain words. */
    public static Map<String, Object> withSay(Map<String, Object> kept) {
        Map<String, Object> out = new LinkedHashMap<>(kept);
        out.put(AudioBridgeKeys.SAY, AudioBridgeKeys.CLEAR.equals(Util.str(kept, AudioBridgeKeys.CONFIDENCE)) ? AudioBridgeKeys.SAY_CLEAR : AudioBridgeKeys.SAY_CHECK);
        return out;
    }
}
