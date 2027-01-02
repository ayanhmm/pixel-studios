package pixelstudios.addons.voicestudio.service;

import pixelstudios.addons.voicestudio.validation.ReadyEqualisers;
import pixelstudios.addons.voicestudio.api.Equalisers;
import pixelstudios.addons.voicestudio.api.VoiceStudioKeys;
import pixelstudios.addons.voicestudio.dao.EqualiserDao;
import pixelstudios.addons.voicestudio.dao.StudioFiles;
import pixelstudios.addons.voicestudio.render.EqualiserFilters;
import pixelstudios.addons.voicestudio.render.SpeechBalance;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.util.Keys;
import pixelstudios.util.Probe;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * (2026-12-26, the owner: "suggest an equaliser: compare settings on the video's own voices and recommend one, with before/after to listen to") Tries every equaliser
 * made for a voice on the voices a video really has, measures each one's balance and names the one nearest to clear speech, or none when the voices are best as they are.
 * Nothing is changed: the person listens and decides.
 */
final class EqualiserAdvice {
    private EqualiserAdvice() {}

    /** Not tried: made for music, for one fault, or for taste. */
    private static final Set<String> NOT_FOR_VOICES = Set.of("flat", "under_voice", "remove_hum", "bass_boost");
    private static final int MOST_VOICES = 12;
    private static final double SAMPLE_S = 12, WORTH_DB = 0.3;

    static Response suggest(Map<String, Object> body) throws IOException, InterruptedException {
        List<String> ids = voices(body);
        if (ids == null) return Response.err(404, "There's no video " + Util.str(body, Keys.VIDEO) + ".");
        List<Path> files = new ArrayList<>();
        for (String id : ids) { Path f = file(id); if (f != null && files.size() < MOST_VOICES) files.add(f); }
        if (files.isEmpty()) return Response.err(409, "It has no voice to listen to yet: make its voices first.");
        double[] before = balance(files, "");
        if (before == null) return Response.err(409, "Nobody speaks in it.");
        List<Map<String, Object>> tried = new ArrayList<>();
        List<double[]> after = new ArrayList<>();
        List<Map<String, Object>> all = new ArrayList<>(ReadyEqualisers.all().values());
        synchronized (Store.LOCK) { all.addAll(EqualiserDao.list()); }
        for (Map<String, Object> e : all) {
            String id = Util.str(e, Keys.ID), filters = NOT_FOR_VOICES.contains(id) ? null : EqualiserFilters.forId(id);
            double[] b = filters == null ? null : balance(files, filters);
            if (b == null) continue;
            tried.add(Util.obj(Keys.ID, id, Keys.NAME, Util.str(e, Keys.NAME), "off", two(SpeechBalance.off(b)), VoiceStudioKeys.FILTERS, filters, "n", after.size()));
            after.add(b);
        }
        double off = two(SpeechBalance.off(before));
        tried.sort(Comparator.comparingDouble(t -> Util.num(t, "off")));
        Map<String, Object> best = tried.isEmpty() || Util.num(tried.get(0), "off") > off - WORTH_DB ? null : tried.get(0);
        String about = best == null ? off > 5 ? "None of the equalisers makes these voices clearer, so none is suggested. They are far from clear recorded speech: a new recording or another voice helps more." : "These voices are already close to clear speech: none of the equalisers brings them closer, so none is suggested."
                : "Closest to clear recorded speech of the " + tried.size() + " tried: " + SpeechBalance.change(before, after.get((int) Util.num(best, "n"))) + ".";
        Map<String, Object> out = Util.obj("suggested", best == null ? "off" : best.get(Keys.ID), Keys.NAME, best == null ? "None" : best.get(Keys.NAME), VoiceStudioKeys.ABOUT, about, "voices", files.size(), "off", off, "tried", tried);
        Path voice = longest(files);
        double long_ = Probe.duration(voice), from = long_ > SAMPLE_S * 1.5 ? (long_ - SAMPLE_S) / 3 : 0;
        out.put("before", StudioFiles.url(EqualiserFilters.render(voice, "", from, SAMPLE_S)));
        for (Map<String, Object> t : tried) {   // the best three can be heard, as loud as the first: a louder one always seems better
            t.remove("n");
            String filters = String.valueOf(t.remove(VoiceStudioKeys.FILTERS));
            if (tried.indexOf(t) < 3) t.put(Keys.URL, StudioFiles.url(EqualiserFilters.renderAsLoud(voice, filters, from, SAMPLE_S)));
        }
        return Response.ok(out);
    }

    /** The audios to listen to: one named, or every voice of a video's scenes. Null: no such video. */
    private static List<String> voices(Map<String, Object> body) {
        if (Util.truthy(body, Keys.AUDIO)) return List.of(Util.str(body, Keys.AUDIO));
        Set<String> ids = new LinkedHashSet<>();
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(Util.str(body, Keys.VIDEO));
            if (reel == null) return null;
            for (Map<String, Object> c : Util.maps(reel.get(Keys.CLIPS))) {
                ids.add(Util.str(Util.map(c.get(Keys.VOICE)), Keys.AUDIO));
                for (Map<String, Object> v : Util.maps(c.get("voice_more"))) ids.add(Util.str(v, Keys.AUDIO));
            }
        }
        ids.remove("");
        return new ArrayList<>(ids);
    }

    private static Path file(String audio) {
        try { Path f = StudioFiles.pieceFile(Util.obj(Keys.AUDIO, audio)); return Files.isRegularFile(f) ? f : null; }
        catch (IllegalArgumentException gone) { return null; }
    }

    /** All the voices' balance as one: the average of each band. */
    private static double[] balance(List<Path> files, String filters) throws IOException, InterruptedException {
        double[] sum = null;
        int n = 0;
        for (Path f : files) {
            double[] b = SpeechBalance.of(f, filters);
            if (b == null) continue;
            if (sum == null) sum = new double[b.length];
            for (int i = 0; i < b.length; i++) sum[i] += b[i];
            n++;
        }
        for (int i = 0; sum != null && i < sum.length; i++) sum[i] /= n;
        return sum;
    }

    private static Path longest(List<Path> files) { return files.stream().max(Comparator.comparingDouble(Probe::duration)).orElseThrow(); }
    private static double two(double v) { return Double.parseDouble(String.format(Locale.ROOT, "%.2f", v)); }
}
