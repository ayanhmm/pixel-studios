package pixelstudios.voices;

import pixelstudios.catalog.Deliveries;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.VoiceSamples;
import pixelstudios.http.Response;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.dao.UserData;
import pixelstudios.util.Keys;
import pixelstudios.util.Probe;
import pixelstudios.util.Util;
import pixelstudios.voices.api.VoiceSampleService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Saving voice samples. Each recording is a copy, cut from a Library sound outside the lock: the sound itself is never changed. */
public final class VoiceSampleSaving implements VoiceSampleService {
    static final String SAID = "said";
    /** A recording asked for: the sound it comes from and the part of it. */
    private record Cut(Path sound, double from, double to) {}

    @Override public Response list() { synchronized (Store.LOCK) { return Response.ok(Util.obj(Keys.VOICE_SAMPLES, VoiceSamples.list())); } }

    @Override public Response save(Map<String, Object> body) {
        String id = Util.str(body, Keys.ID);
        List<Object> tags = MediaDetails.tags(body.get(Keys.TAGS));
        if (body.containsKey(Keys.TAGS) && tags == null) return Response.err(400, MediaDetails.TAGS_ERROR);
        List<Path> made = new ArrayList<>();
        try {
            Cut main;
            List<Cut> cuts = new ArrayList<>();
            synchronized (Store.LOCK) {
                Map<String, Object> was = id.isEmpty() ? null : VoiceSamples.get(id);
                if (!id.isEmpty() && was == null) return Response.err(404, "No such voice sample.");
                String bad = VoiceSampleValidator.error(body, was);
                if (bad != null) return Response.err(400, bad);
                main = cutOf(body);
                for (Map<String, Object> v : Util.maps(body.get(Keys.VARIANTS))) cuts.add(cutOf(v));
            }
            Map<String, Object> recording = record(main, made);
            List<Map<String, Object>> recordings = new ArrayList<>();
            for (Cut c : cuts) recordings.add(record(c, made));
            synchronized (Store.LOCK) {
                Map<String, Object> was = id.isEmpty() ? null : VoiceSamples.get(id);
                if (!id.isEmpty() && was == null) throw new IllegalArgumentException("The voice sample was deleted meanwhile.");
                Map<String, Object> x = was != null ? new LinkedHashMap<>(was) : Util.obj(Keys.ID, Util.newId(VoiceSamples.PREFIX), Keys.CREATED, Util.stamp());
                for (String k : List.of(Keys.NAME, Keys.DESCRIPTION, Keys.LANGUAGE, SAID)) if (body.containsKey(k) || !x.containsKey(k)) x.put(k, Util.str(body, k).strip());
                if (body.containsKey(Keys.TAGS)) x.put(Keys.TAGS, tags); else x.putIfAbsent(Keys.TAGS, new ArrayList<>());
                x.put(Keys.SAMPLE_OK, true);
                x.putAll(recording);
                if (body.containsKey(Keys.VARIANTS)) x.put(Keys.VARIANTS, variants(Util.maps(body.get(Keys.VARIANTS)), recordings, was)); else x.putIfAbsent(Keys.VARIANTS, new ArrayList<>());
                x.put(Keys.UPDATED, Util.stamp());
                List<Path> left = was == null ? List.of() : filesOf(was);
                VoiceSamples.put(Util.str(x, Keys.ID), x);
                StoreFiles.writeJson(VoiceSamples.json(Util.str(x, Keys.ID)), x);
                List<Path> kept = filesOf(x), gone = left.stream().filter(f -> !kept.contains(f)).toList();
                if (!gone.isEmpty()) Bin.put(Keys.FILE, "Earlier recording of “" + Util.str(x, Keys.NAME) + "”", gone, Util.obj());
                made.clear();
                return Response.ok(VoiceSamples.out(x));
            }
        } catch (IllegalArgumentException e) {
            return Response.err(400, e.getMessage());
        } catch (IOException e) {
            return Response.err(502, "The recording couldn't be cut: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Response.err(500, "Interrupted");
        } finally {
            for (Path f : made) try { Files.deleteIfExists(f); } catch (IOException ignored) { /* a copy nothing uses */ }   // not saved after all
        }
    }

    @Override public Response delete(String id) {
        synchronized (Store.LOCK) {
            Map<String, Object> x = VoiceSamples.get(id);
            if (x == null) return Response.err(404, "No such voice sample.");
            List<String> users = VoiceSamples.users(id);
            if (!users.isEmpty()) return Response.err(400, "It's the voice of " + String.join(", ", users.subList(0, Math.min(5, users.size()))) + (users.size() > 5 ? "…" : "") + ". Take it off them first.");
            VoiceSamples.remove(id);
            List<Path> files = new ArrayList<>(filesOf(x));
            files.add(VoiceSamples.json(id));
            Bin.put(VoiceSamples.BIN_KIND, Util.str(x, Keys.NAME), files, Util.obj(Keys.ID, id));
            StoreChanges.touch(VoiceSamples.json(id));
            return Response.ok(Util.obj(Keys.OK, true));
        }
    }

    /** What is asked of a Library sound, or null when no new recording is. Under the lock. */
    private static Cut cutOf(Map<String, Object> b) {
        if (!Util.truthy(b, Keys.AUDIO)) return null;
        Map<String, Object> a = Store.AUDIO.get(Util.str(b, Keys.AUDIO));
        Path f = a == null ? null : Bin.ud(Util.str(a, Keys.FILE));
        if (f == null || !Files.isRegularFile(f)) throw new IllegalArgumentException("That sound isn't in the Library any more: choose another.");
        double from = Util.num(b, Keys.FROM), long_ = Probe.duration(f), to = b.get(Keys.TO) instanceof Number n && n.doubleValue() > 0 ? Math.min(n.doubleValue(), long_) : Math.min(long_, from + VoiceSamples.LONGEST);
        if (to - from < VoiceSamples.SHORTEST - 0.01 || to - from > VoiceSamples.LONGEST + 0.01) throw new IllegalArgumentException("A recording is " + (int) VoiceSamples.SHORTEST + " to " + (int) VoiceSamples.LONGEST + " seconds long: choose another part of the sound.");
        return new Cut(f, from, to);
    }

    /** The part as a file of its own (WAV, mono, 24 kHz: what voice models take): {file, duration}, {} for none. */
    private static Map<String, Object> record(Cut c, List<Path> made) throws IOException, InterruptedException {
        if (c == null) return Map.of();
        Files.createDirectories(VoiceSamples.files());
        Path out = VoiceSamples.files().resolve(Util.newId("rec") + ".wav");
        made.add(out);
        VoiceTiming.ffmpeg(List.of("-ss", String.format(Locale.ROOT, "%.3f", c.from()), "-t", String.format(Locale.ROOT, "%.3f", c.to() - c.from()), "-i", c.sound().toString(), "-vn", "-ac", "1", "-ar", String.valueOf(Voice.SR), "-c:a", "pcm_s16le", out.toString()));
        double length = Probe.duration(out);
        if (length <= 0) throw new IOException("nothing was left of it.");
        return Util.obj(Keys.FILE, UserData.relative(out), Keys.DURATION, length);
    }

    private static List<Object> variants(List<Map<String, Object>> sent, List<Map<String, Object>> recordings, Map<String, Object> was) {
        List<Object> out = new ArrayList<>();
        for (int i = 0; i < sent.size(); i++) {
            Map<String, Object> v = sent.get(i), old = VoiceSampleValidator.find(was, Util.str(v, Keys.ID));
            if (old == null && recordings.get(i).isEmpty()) throw new IllegalArgumentException("A variant was taken away meanwhile: open the sample again.");
            Map<String, Object> x = old != null ? new LinkedHashMap<>(old) : Util.obj(Keys.ID, Util.newId("vv"));
            if (v.containsKey(Keys.DELIVERY)) x.put(Keys.DELIVERY, Deliveries.nameOf(v.get(Keys.DELIVERY)));
            if (v.containsKey(SAID) || !x.containsKey(SAID)) x.put(SAID, Util.str(v, SAID).strip());
            x.putAll(recordings.get(i));
            out.add(x);
        }
        return out;
    }

    private static List<Path> filesOf(Map<String, Object> x) {
        List<Path> out = new ArrayList<>();
        out.add(Bin.ud(Util.str(x, Keys.FILE)));
        for (Map<String, Object> v : VoiceSamples.variants(x)) out.add(Bin.ud(Util.str(v, Keys.FILE)));
        out.removeIf(java.util.Objects::isNull);
        return out;
    }
}
