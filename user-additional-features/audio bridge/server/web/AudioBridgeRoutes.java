package pixelstudios.addons.audiobridge.web;

import pixelstudios.addons.audiobridge.api.AudioBridgeKeys;
import pixelstudios.addons.audiobridge.beats.StrongBeats;
import pixelstudios.addons.audiobridge.dao.BeatStore;
import pixelstudios.addons.audiobridge.service.BeatJobs;
import pixelstudios.addons.audiobridge.service.VideoCuts;
import pixelstudios.addons.audiobridge.validation.BeatsValidator;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * /api/audio-bridge:
 * GET peaks/&lt;sound&gt; (the wave to draw: {rate: 100 a second, peaks: 0 to 100}); GET beats/&lt;sound&gt; (the kept beats, or {none: true}); POST beats/&lt;sound&gt; {beats, strong, bar, tempo?} keeps beats changed
 * by hand ({beats: null} takes them away); POST find {audio, bar?} starts finding a song's beats; GET job; POST cancel;
 * videos/&lt;video&gt; (GET, and POST cut, suggest, restore, off, marks): a video's scenes cut to a song.
 */
public final class AudioBridgeRoutes {
    private final BeatJobs jobs;

    public AudioBridgeRoutes(BeatJobs jobs) { this.jobs = jobs; }

    public Response route(Request q) throws IOException {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("audio-bridge")) return null;
        if (q.is("GET", "audio-bridge", "job")) return Response.ok(jobs.job());
        if (q.is("POST", "audio-bridge", "cancel")) return Response.ok(jobs.cancel());
        if (q.is("POST", "audio-bridge", "find")) return find(q.body());
        if (p.size() >= 3 && p.get(1).equals("videos")) return videos(q, p);
        if (p.size() == 3 && p.get(1).equals("peaks") && q.method().equals("GET")) return peaks(p.get(2));
        if (p.size() == 3 && p.get(1).equals("beats")) {
            String id = p.get(2);
            Map<String, Object> a = Store.AUDIO.get(id);
            if (a == null || !BeatStore.safeId(id)) return Response.err(404, "No such sound.");
            if (q.method().equals("GET")) {
                Map<String, Object> kept = BeatStore.read(id);
                return Response.ok(kept == null ? Util.obj("none", true) : BeatJobs.withSay(kept));
            }
            if (q.method().equals("POST")) return save(id, a, q.body());
        }
        return null;
    }

    /** /api/audio-bridge/videos/&lt;video&gt;: GET the strip; POST cut, suggest, restore, off, marks (see {@link VideoCuts}). */
    private static Response videos(Request q, List<String> p) throws IOException {
        String rid = p.get(2);
        if (p.size() == 3 && q.method().equals("GET")) return VideoCuts.status(rid);
        if (p.size() != 4 || !q.method().equals("POST")) return null;
        Map<String, Object> body = q.body();
        return switch (p.get(3)) {
            case "cut" -> VideoCuts.cut(rid, body);
            case "suggest" -> VideoCuts.suggest(rid, body);
            case "restore" -> VideoCuts.restore(rid, body);
            case "off" -> VideoCuts.off(rid, body);
            case "marks" -> VideoCuts.marks(rid);
            default -> null;
        };
    }

    private static Response peaks(String id) throws IOException {
        Map<String, Object> a = Store.AUDIO.get(id);
        java.nio.file.Path file = a == null ? null : pixelstudios.store.Bin.ud(Util.str(a, Keys.FILE));
        if (file == null || !java.nio.file.Files.isRegularFile(file)) return Response.err(404, "No such sound.");
        if (Util.num(a, Keys.DURATION) > AudioBridgeKeys.LONGEST) return Response.err(400, "Songs up to 10 minutes long only.");
        int[] peaks = pixelstudios.addons.audiobridge.beats.SongStream.peaks(file);
        return Response.ok(Util.obj("rate", (long) pixelstudios.addons.audiobridge.beats.SongStream.PEAKS_A_SECOND, "peaks", java.util.Arrays.stream(peaks).mapToObj(x -> (Object) (long) x).toList()));
    }

    private Response find(Map<String, Object> body) {
        String id = Util.str(body, AudioBridgeKeys.AUDIO);
        Map<String, Object> a = Store.AUDIO.get(id);
        String no = BeatJobs.refusal(a);
        if (no != null) return Response.err(a == null ? 404 : 400, no);
        Object bar = body.getOrDefault(AudioBridgeKeys.BAR, 4L);
        if (!(bar instanceof Number b) || !StrongBeats.allowed(b.intValue()) || b.doubleValue() != b.intValue()) return Response.err(400, "bar is 3, 4, 6, 7 or 8 beats");
        Map<String, Object> out = jobs.start(id, ((Number) bar).intValue());
        if (out == null) return Response.err(409, "Beats are being found for another song. Wait for it to finish, or press Cancel.");
        if (out.containsKey(AudioBridgeKeys.ERROR) && !out.containsKey(AudioBridgeKeys.STATE)) return Response.err(400, Util.str(out, AudioBridgeKeys.ERROR));
        return Response.ok(out);
    }

    private Response save(String id, Map<String, Object> a, Map<String, Object> body) throws IOException {
        if (body.containsKey(AudioBridgeKeys.BEATS) && body.get(AudioBridgeKeys.BEATS) == null) {
            BeatStore.delete(id);
            return Response.ok(Util.obj("none", true));
        }
        Map<String, Object> clean = BeatsValidator.clean(body, Util.num(a, Keys.DURATION));
        if (clean == null) return Response.err(400, BeatsValidator.ERROR);
        Map<String, Object> was = BeatStore.read(id);
        clean.put(AudioBridgeKeys.AUDIO, id);
        clean.put(AudioBridgeKeys.CONFIDENCE, was == null ? AudioBridgeKeys.CHECK : Util.str(was, AudioBridgeKeys.CONFIDENCE));
        clean.put(AudioBridgeKeys.SOURCE, AudioBridgeKeys.EDITED);
        clean.put(AudioBridgeKeys.MADE, Util.stamp());
        Map<String, Object> keep = new java.util.LinkedHashMap<>();   // the same order as found beats
        for (String k : List.of(AudioBridgeKeys.AUDIO, AudioBridgeKeys.TEMPO, AudioBridgeKeys.BAR, AudioBridgeKeys.BEATS, AudioBridgeKeys.STRONG, AudioBridgeKeys.CONFIDENCE, AudioBridgeKeys.SOURCE, AudioBridgeKeys.MADE)) keep.put(k, clean.get(k));
        BeatStore.write(id, keep);
        return Response.ok(BeatJobs.withSay(keep));
    }
}
