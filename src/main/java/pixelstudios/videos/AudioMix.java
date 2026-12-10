package pixelstudios.videos;

import pixelstudios.util.Probe;
import pixelstudios.store.SiteData;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** A video's audio tracks, mixed. */
public final class AudioMix {
    // ------------------------------------------------------------ a video's audio tracks
    /** Why a video's audio setting can't be used, or null. */
    public static String audioError(Object o) {
        if (o == null) return null;
        if (!(o instanceof Map)) return "audio must be an object";
        Map<String, Object> a = U.map(o);
        if (a.get("clip_volume") != null && (U.num(a, "clip_volume") < 0 || U.num(a, "clip_volume") > 200)) return "clip_volume must be 0 to 200 (%)";
        List<Map<String, Object>> ts = U.maps(a.get("tracks"));
        if (ts.size() > 8) return "at most 8 sounds";
        for (Map<String, Object> t : ts) {
            if (!Store.AUDIO.containsKey(U.str(t, "id"))) return "there's no audio '" + U.str(t, "id") + "' in Connections";
            if (U.num(t, "volume") < 0 || U.num(t, "volume") > 300) return "a sound's volume must be 0 to 300 (%)";
            for (String k : List.of("start", "end", "offset", "fade_in", "fade_out")) if (U.num(t, k) < 0) return k + " can't be negative";
            if (U.num(t, "end") > 0 && U.num(t, "end") < U.num(t, "start") + 0.2) return "a sound must end after it starts";
        }
        return null;
    }

    /** A video's background music: {id: an audio file, volume 0–100 % (low: 12 by default), fade_in, fade_out 0–10 s}, or null. */
    public static String backgroundError(Object o) {
        if (o == null) return null;
        if (!(o instanceof Map)) return "background_music must be {id, volume?, fade_in?, fade_out?} or null";
        Map<String, Object> b = U.map(o);
        if (!Store.AUDIO.containsKey(U.str(b, "id"))) return "there's no audio '" + U.str(b, "id") + "' in Connections";
        if (b.get("volume") != null && (U.num(b, "volume") < 0 || U.num(b, "volume") > 100)) return "its volume must be 0 to 100 (%)";
        for (String k : List.of("fade_in", "fade_out")) if (b.get(k) != null && (U.num(b, k) < 0 || U.num(b, k) > 10)) return k + " must be 0 to 10 s";
        return null;
    }

    /** The video's sound with its background music added: from the start to the end, looped, quietly under everything. */
    public static Map<String, Object> withBackground(Map<String, Object> audio, Map<String, Object> reel) {
        Map<String, Object> b = U.map(reel.get("background_music"));
        String id = U.str(b, "id");
        if (id.isEmpty() || !Store.AUDIO.containsKey(id)) return audio;
        List<Map<String, Object>> tracks = new ArrayList<>(U.maps(audio == null ? null : audio.get("tracks")));
        for (Map<String, Object> t : tracks) if (U.str(t, "id").equals(id)) return audio;   // already one of its sounds
        tracks.add(U.obj("id", id, "volume", b.get("volume") == null ? 12.0 : U.num(b, "volume"), "start", 0.0, "offset", 0.0, "loop", true,
                "fade_in", b.get("fade_in") == null ? 1.0 : U.num(b, "fade_in"), "fade_out", b.get("fade_out") == null ? 2.0 : U.num(b, "fade_out"), "background", true));
        Map<String, Object> out = new java.util.LinkedHashMap<>(audio == null ? U.obj("clip_volume", 100.0) : audio);
        out.put("tracks", tracks);
        return out;
    }

    static final List<String> MODES = List.of("clips", "music", "mix");

    /** A project's sound for its videos: {mode: clips (their own sound only) | music (music instead; clips start muted) |
     *  mix (music over the clips' sound), pool: [audio ids, given out in turn to new videos], volume, loop, fade_in, fade_out, site}. */
    public static String projectAudioError(Object o) {
        if (o == null) return null;
        if (!(o instanceof Map)) return "audio must be an object";
        Map<String, Object> a = U.map(o);
        if (a.get("mode") != null && !MODES.contains(U.str(a, "mode"))) return "mode must be clips, music or mix";
        for (Object id : U.list(a.get("pool"))) if (!Store.AUDIO.containsKey(String.valueOf(id))) return "there's no audio '" + id + "' in Connections";
        if (U.num(a, "volume") < 0 || U.num(a, "volume") > 300) return "volume must be 0 to 300 (%)";
        if (U.num(a, "fade_in") < 0 || U.num(a, "fade_out") < 0) return "fades can't be negative";
        if (U.truthy(a, "site") && !"audio".equals(Config.siteKind(SiteData.allSites().get(U.str(a, "site"))))) return "site must be one of Catalog → Audios";
        return null;
    }

    /** What a video sounds like: its own setting, else the project's (with the music it was given in turn). */
    public static Map<String, Object> audioFor(Map<String, Object> project, Map<String, Object> reel) {
        if (reel.get("audio") instanceof Map<?, ?> own) return U.map(own);
        Map<String, Object> pa = U.map(project == null ? null : project.get("audio"));
        String mode = U.str(pa, "mode");
        if (mode.isEmpty() || mode.equals("clips")) return null;
        String pick = U.str(reel, "audio_pick");
        if (!Store.AUDIO.containsKey(pick)) return null;
        Map<String, Object> t = U.obj("id", pick, "volume", pa.get("volume") == null ? (mode.equals("mix") ? 35.0 : 100.0) : U.num(pa, "volume"),
                "start", 0.0, "offset", 0.0, "loop", !pa.containsKey("loop") || U.truthy(pa, "loop"), "fade_in", U.num(pa, "fade_in"), "fade_out", pa.get("fade_out") == null ? 1.0 : U.num(pa, "fade_out"));
        return U.obj("clip_volume", 100.0, "tracks", List.of(t), "from_project", true);
    }

    /** A new video gets the next music and picture from the project's pools (round robin). Call under the lock. */
    public static void assignPicks(Map<String, Object> project, Map<String, Object> reel) {
        Map<String, Object> rr = U.map(project.get("rr"));
        List<Object> pool = U.list(U.map(project.get("audio")).get("pool"));
        if (!pool.isEmpty()) {
            long n = (long) U.num(rr, "audio");
            reel.put("audio_pick", String.valueOf(pool.get((int) (n % pool.size()))));
            rr.put("audio", n + 1);
        }
        List<Object> pics = U.list(project.get("thumb_pool"));
        if (!pics.isEmpty() && "pool".equals(U.str(project, "thumb_mode"))) {
            long n = (long) U.num(rr, "thumb");
            reel.put("thumb_pick", String.valueOf(pics.get((int) (n % pics.size()))));
            rr.put("thumb", n + 1);
        }
        if (!rr.isEmpty()) { project.put("rr", rr); StoreSaves.saveProject(project); }
    }

    /**
     * A video's sound with each scene's voice added (clip.voice, made by the studio): every voice plays from its scene's
     * start in the finished video (0.15 s in, as the scene's words are timed) to the scene's end, worked out at Build from
     * the clips joined, in their order and at their lengths (trims, cuts and speed included), so reordering or a new
     * length needs nothing else. A voice already among the video's tracks (added by hand) isn't added again.
     * Other tracks (music) are kept as they are. Returns audio unchanged when there's no voice to add.
     */
    static Map<String, Object> withVoices(Map<String, Object> audio, List<Map<String, Object>> clips, List<VideoBuild.Part> parts) { return withVoices(audio, clips, parts, 100); }
    /** voiceVolume: the video's voice volume (%), 100 = as made (2026-12-02). */
    static Map<String, Object> withVoices(Map<String, Object> audio, List<Map<String, Object>> clips, List<VideoBuild.Part> parts, double voiceVolume) {
        List<Map<String, Object>> tracks = new ArrayList<>(U.maps(audio == null ? null : audio.get("tracks")));
        java.util.Set<String> have = new java.util.HashSet<>();
        for (Map<String, Object> t : tracks) have.add(U.str(t, "id"));
        double at = 0;
        int added = 0;
        for (int i = 0; i < clips.size() && i < parts.size(); i++) {
            VideoBuild.Part p = parts.get(i);
            double full = p.duration() > 0 ? p.duration() : Math.max(0.1, Probe.duration(p.src())), len = p.length(full);
            String id = U.str(U.map(clips.get(i).get("voice")), "audio");
            if (!id.isEmpty() && Store.AUDIO.containsKey(id) && !have.contains(id)) {
                double start = at + Math.min(0.15, len / 4);
                tracks.add(U.obj("id", id, "volume", voiceVolume, "start", start, "end", at + len, "offset", 0.0, "loop", false, "fade_out", 0.05, "voice", true));
                have.add(id);
                added++;
            }
            // (2026-12-08) its voice pieces after the first, where the page timed them (seconds into the scene as drawn),
            // after its trim and speed; one that starts in a cut-off part is left out, one running past the scene's end stops there
            java.util.Set<String> pieces = new java.util.HashSet<>();   // (code review 2026-12-08 #22) only the pieces it has now
            for (Map<String, Object> pc : U.maps(clips.get(i).get("voice_more"))) pieces.add(U.str(pc, "audio"));
            for (Map<String, Object> x : U.maps(clips.get(i).get("voice_times"))) {
                String pid = U.str(x, "audio");
                if (!Store.AUDIO.containsKey(pid) || !pieces.contains(pid)) continue;
                double t = (U.num(x, "at") - p.start()) / p.speed();
                if (t < 0 || t > len - 0.05) continue;
                tracks.add(U.obj("id", pid, "volume", voiceVolume, "start", at + t, "end", at + len, "offset", 0.0, "loop", false, "fade_out", 0.05, "voice", true));
                added++;
            }
            at += len;
        }
        if (added == 0) return audio;
        Map<String, Object> out = new java.util.LinkedHashMap<>(audio == null ? U.obj("clip_volume", 100.0) : audio);
        out.put("tracks", tracks);
        return out;
    }

    /**
     * Each scene's sound effects (its template's or its own SFX, timed by the page: clip.sfx_times [{audio, at, volume}],
     * seconds into the scene as drawn) placed at its scene in the joined video, after its trim and speed; one that falls
     * in a cut-off part is left out. Other tracks stay as they are.
     */
    public static Map<String, Object> withSfx(Map<String, Object> audio, List<Map<String, Object>> clips, List<VideoBuild.Part> parts) {
        List<Map<String, Object>> tracks = new ArrayList<>(U.maps(audio == null ? null : audio.get("tracks")));
        double at = 0;
        int added = 0;
        for (int i = 0; i < clips.size() && i < parts.size(); i++) {
            VideoBuild.Part p = parts.get(i);
            double full = p.duration() > 0 ? p.duration() : Math.max(0.1, Probe.duration(p.src())), len = p.length(full);
            for (Map<String, Object> x : U.maps(clips.get(i).get("sfx_times"))) {
                String id = U.str(x, "audio");
                if (!Store.AUDIO.containsKey(id)) continue;
                double t = (U.num(x, "at") - p.start()) / p.speed();   // in the scene as it's kept
                if (t < 0 || t > len - 0.05) continue;
                tracks.add(U.obj("id", id, "volume", x.get("volume") == null ? 100.0 : U.num(x, "volume"), "start", at + t, "offset", 0.0, "loop", false, "fade_out", 0.05, "sfx", true));
                added++;
            }
            at += len;
        }
        if (added == 0) return audio;
        Map<String, Object> out = new java.util.LinkedHashMap<>(audio == null ? U.obj("clip_volume", 100.0) : audio);
        out.put("tracks", tracks);
        return out;
    }

    /**
     * The extra inputs and filter text that mix a video's tracks into its sound: [a] (the joined clips' sound) becomes
     * [aout]. Returns null when there's nothing to add.
     */
    static String mix(Map<String, Object> audio, double total, List<String> inputs, int next) {
        if (audio == null) return null;
        List<Map<String, Object>> ts = new ArrayList<>();
        for (Map<String, Object> t : U.maps(audio.get("tracks"))) if (Store.AUDIO.containsKey(U.str(t, "id"))) ts.add(t);
        double cv = audio.get("clip_volume") == null ? 100 : U.num(audio, "clip_volume");
        if (ts.isEmpty() && cv == 100 && !"normal".equals(U.str(audio, "loudness"))) return null;
        StringBuilder f = new StringBuilder(String.format(Locale.ROOT, "[a]volume=%.2f[a0];", cv / 100));
        StringBuilder mixIn = new StringBuilder("[a0]");
        int k = 0;
        for (Map<String, Object> t : ts) {
            Path file = Config.UD.resolve(U.str(Store.AUDIO.get(U.str(t, "id")), "file"));
            if (U.truthy(t, "loop")) inputs.addAll(List.of("-stream_loop", "-1"));
            inputs.addAll(List.of("-i", file.toString()));
            long delay = Math.round(U.num(t, "start") * 1000);
            double vol = t.get("volume") == null ? 100 : U.num(t, "volume");
            // how long it plays: until its end time, else to the end of the video; fades at both ends of that
            double len = U.num(t, "end") > U.num(t, "start") ? U.num(t, "end") - U.num(t, "start") : Math.max(0.2, total - U.num(t, "start"));
            double fi = Math.min(U.num(t, "fade_in"), len / 2), fo = Math.min(U.num(t, "fade_out"), len / 2);
            String fades = (fi > 0 ? String.format(Locale.ROOT, ",afade=t=in:st=0:d=%.2f", fi) : "")
                    + (fo > 0 ? String.format(Locale.ROOT, ",afade=t=out:st=%.3f:d=%.2f", len - fo, fo) : "");
            f.append(String.format(Locale.ROOT, "[%d:a:0]atrim=start=%.3f,asetpts=PTS-STARTPTS,atrim=duration=%.3f,aresample=44100,aformat=sample_fmts=fltp:channel_layouts=stereo,volume=%.2f%s,adelay=%d|%d[t%d];",
                    next + k, U.num(t, "offset"), len, vol / 100, fades, delay, delay, k));
            mixIn.append("[t").append(k).append(']');
            k++;
        }
        double fade = Math.max(0, total - 1);
        // (2026-12-02) levelled to about -16 LUFS when the video asks for it; always a limiter at -1 dB last, so a raised voice
        // plus effects can't clip
        String level = "normal".equals(U.str(audio, "loudness")) ? ",loudnorm=I=-16:TP=-1.5:LRA=11,aresample=44100" : "";
        f.append(mixIn).append(String.format(Locale.ROOT, "amix=inputs=%d:duration=first:normalize=0%s,alimiter=limit=0.891:level=false,afade=t=out:st=%.3f:d=1[aout]", k + 1, level, fade));
        return f.toString();
    }
}
