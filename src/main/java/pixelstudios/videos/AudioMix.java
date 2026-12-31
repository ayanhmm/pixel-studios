package pixelstudios.videos;

import pixelstudios.util.Keys;
import pixelstudios.videos.api.VideoKeys;
import pixelstudios.util.Probe;
import pixelstudios.store.SiteData;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.config.Config;
import pixelstudios.util.Util;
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
        Map<String, Object> a = Util.map(o);
        if (a.get(Keys.CLIP_VOLUME) != null && (Util.num(a, Keys.CLIP_VOLUME) < 0 || Util.num(a, Keys.CLIP_VOLUME) > 200)) return "clip_volume must be 0 to 200 (%)";
        List<Map<String, Object>> ts = Util.maps(a.get(Keys.TRACKS));
        if (ts.size() > 8) return "at most 8 sounds";
        for (Map<String, Object> t : ts) {
            if (!Store.AUDIO.containsKey(Util.str(t, Keys.ID))) return "there's no audio '" + Util.str(t, Keys.ID) + "' in Connections";
            if (Util.num(t, Keys.VOLUME) < 0 || Util.num(t, Keys.VOLUME) > 300) return "a sound's volume must be 0 to 300 (%)";
            for (String k : List.of("start", "end", "offset", "fade_in", "fade_out")) if (Util.num(t, k) < 0) return k + " can't be negative";
            if (Util.num(t, Keys.END) > 0 && Util.num(t, Keys.END) < Util.num(t, Keys.START) + 0.2) return "a sound must end after it starts";
        }
        return null;
    }

    /**
     * A video's music (its Video music card): {id: an audio file, volume 0–100 % (low: 12 by default), fade_in, fade_out 0–10 s,
     * from, to: the part of the song in seconds (to 0 or missing: its end), loop: false plays it once}, or null.
     */
    public static String backgroundError(Object o) {
        if (o == null) return null;
        if (!(o instanceof Map)) return "background_music must be {id, volume?, fade_in?, fade_out?, from?, to?, loop?} or null";
        Map<String, Object> b = Util.map(o);
        if (!Store.AUDIO.containsKey(Util.str(b, Keys.ID))) return "there's no audio '" + Util.str(b, Keys.ID) + "' in Connections";
        if (b.get(Keys.VOLUME) != null && (Util.num(b, Keys.VOLUME) < 0 || Util.num(b, Keys.VOLUME) > 100)) return "its volume must be 0 to 100 (%)";
        for (String k : List.of("fade_in", "fade_out")) if (b.get(k) != null && (Util.num(b, k) < 0 || Util.num(b, k) > 10)) return k + " must be 0 to 10 s";
        for (String k : List.of(Keys.FROM, Keys.TO)) if (b.get(k) != null && !(b.get(k) instanceof Number n && n.doubleValue() >= 0 && n.doubleValue() <= 36000)) return k + " must be seconds into the song";
        if (Util.num(b, Keys.TO) > 0 && Util.num(b, Keys.TO) < Util.num(b, Keys.FROM) + 0.5) return "to must be after from";
        if (b.get(Keys.LOOP) != null && !(b.get(Keys.LOOP) instanceof Boolean)) return "loop must be true or false";
        return null;
    }

    /** The video's sound with its background music added: from the video's start, the part of the song it plays, looped unless it says not or stops, quietly under everything. */
    public static Map<String, Object> withBackground(Map<String, Object> audio, Map<String, Object> reel) {
        Map<String, Object> b = Util.map(reel.get(Keys.BACKGROUND_MUSIC));
        String id = Util.str(b, Keys.ID);
        if (id.isEmpty() || !Store.AUDIO.containsKey(id)) return audio;
        List<Map<String, Object>> tracks = new ArrayList<>(Util.maps(audio == null ? null : audio.get(Keys.TRACKS)));
        for (Map<String, Object> t : tracks) if (Util.str(t, Keys.ID).equals(id)) return audio;   // already one of its sounds
        double from = Util.num(b, Keys.FROM), to = Util.num(b, Keys.TO);
        Map<String, Object> track = Util.obj(Keys.ID, id, Keys.VOLUME, b.get(Keys.VOLUME) == null ? 12.0 : Util.num(b, Keys.VOLUME), Keys.START, 0.0, Keys.OFFSET, from, Keys.LOOP, to <= 0 && !Boolean.FALSE.equals(b.get(Keys.LOOP)),
                Keys.FADE_IN, b.get(Keys.FADE_IN) == null ? 1.0 : Util.num(b, Keys.FADE_IN), Keys.FADE_OUT, b.get(Keys.FADE_OUT) == null ? 2.0 : Util.num(b, Keys.FADE_OUT), Keys.BACKGROUND, true);
        if (to > 0) track.put(Keys.END, to - from);
        tracks.add(track);
        Map<String, Object> out = new java.util.LinkedHashMap<>(audio == null ? Util.obj(Keys.CLIP_VOLUME, 100.0) : audio);
        out.put(Keys.TRACKS, tracks);
        return out;
    }

    /** (2026-12-31) Whether the video keeps its scenes' own voices silent (one long voice among its sounds speaks instead). */
    public static boolean scenesSilent(Map<String, Object> reel) { return Boolean.TRUE.equals(reel.get(VideoKeys.SCENES_SILENT)); }

    static final List<String> MODES = List.of("clips", "music", "mix");

    /** A project's sound for its videos: {mode: clips (their own sound only) | music (music instead; clips start muted) |
     *  mix (music over the clips' sound), pool: [audio ids, given out in turn to new videos], volume, loop, fade_in, fade_out, site}. */
    public static String projectAudioError(Object o) {
        if (o == null) return null;
        if (!(o instanceof Map)) return "audio must be an object";
        Map<String, Object> a = Util.map(o);
        if (a.get(Keys.MODE) != null && !MODES.contains(Util.str(a, Keys.MODE))) return "mode must be clips, music or mix";
        for (Object id : Util.list(a.get(VideoKeys.POOL))) if (!Store.AUDIO.containsKey(String.valueOf(id))) return "there's no audio '" + id + "' in Connections";
        if (Util.num(a, Keys.VOLUME) < 0 || Util.num(a, Keys.VOLUME) > 300) return "volume must be 0 to 300 (%)";
        if (Util.num(a, Keys.FADE_IN) < 0 || Util.num(a, Keys.FADE_OUT) < 0) return "fades can't be negative";
        if (Util.truthy(a, Keys.SITE) && !"audio".equals(Config.siteKind(SiteData.allSites().get(Util.str(a, Keys.SITE))))) return "site must be one of Catalog → Audios";
        return null;
    }

    /** What a video sounds like: its own setting, else the project's (with the music it was given in turn). */
    public static Map<String, Object> audioFor(Map<String, Object> project, Map<String, Object> reel) {
        if (reel.get(Keys.AUDIO) instanceof Map<?, ?> own) return Util.map(own);
        Map<String, Object> pa = Util.map(project == null ? null : project.get(Keys.AUDIO));
        String mode = Util.str(pa, Keys.MODE);
        if (mode.isEmpty() || mode.equals("clips")) return null;
        String pick = Util.str(reel, VideoKeys.AUDIO_PICK);
        if (!Store.AUDIO.containsKey(pick)) return null;
        Map<String, Object> t = Util.obj(Keys.ID, pick, Keys.VOLUME, pa.get(Keys.VOLUME) == null ? (mode.equals("mix") ? 35.0 : 100.0) : Util.num(pa, Keys.VOLUME),
                Keys.START, 0.0, Keys.OFFSET, 0.0, Keys.LOOP, !pa.containsKey(Keys.LOOP) || Util.truthy(pa, Keys.LOOP), Keys.FADE_IN, Util.num(pa, Keys.FADE_IN), Keys.FADE_OUT, pa.get(Keys.FADE_OUT) == null ? 1.0 : Util.num(pa, Keys.FADE_OUT));
        return Util.obj(Keys.CLIP_VOLUME, 100.0, Keys.TRACKS, List.of(t), VideoKeys.FROM_PROJECT, true);
    }

    /** A new video gets the next music and picture from the project's pools (round robin). Call under the lock. */
    public static void assignPicks(Map<String, Object> project, Map<String, Object> reel) {
        Map<String, Object> rr = Util.map(project.get(VideoKeys.RR));
        List<Object> pool = Util.list(Util.map(project.get(Keys.AUDIO)).get(VideoKeys.POOL));
        if (!pool.isEmpty()) {
            long n = (long) Util.num(rr, Keys.AUDIO);
            reel.put(VideoKeys.AUDIO_PICK, String.valueOf(pool.get((int) (n % pool.size()))));
            rr.put(Keys.AUDIO, n + 1);
        }
        List<Object> pics = Util.list(project.get(Keys.THUMB_POOL));
        if (!pics.isEmpty() && "pool".equals(Util.str(project, Keys.THUMB_MODE))) {
            long n = (long) Util.num(rr, Keys.THUMB);
            reel.put(VideoKeys.THUMB_PICK, String.valueOf(pics.get((int) (n % pics.size()))));
            rr.put(Keys.THUMB, n + 1);
        }
        if (!rr.isEmpty()) { project.put(VideoKeys.RR, rr); StoreSaves.saveProject(project); }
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
        List<Map<String, Object>> tracks = new ArrayList<>(Util.maps(audio == null ? null : audio.get(Keys.TRACKS)));
        java.util.Set<String> have = new java.util.HashSet<>();
        for (Map<String, Object> t : tracks) have.add(Util.str(t, Keys.ID));
        double at = 0;
        int added = 0;
        for (int i = 0; i < clips.size() && i < parts.size(); i++) {
            VideoBuild.Part p = parts.get(i);
            double full = p.duration() > 0 ? p.duration() : Math.max(0.1, Probe.duration(p.src())), len = p.length(full);
            String id = Util.str(Util.map(clips.get(i).get(Keys.VOICE)), Keys.AUDIO);
            if (!id.isEmpty() && Store.AUDIO.containsKey(id) && !have.contains(id)) {
                double start = at + Math.min(0.15, len / 4);
                tracks.add(Util.obj(Keys.ID, id, Keys.VOLUME, voiceVolume, Keys.START, start, Keys.END, at + len, Keys.OFFSET, 0.0, Keys.LOOP, false, Keys.FADE_OUT, 0.05, Keys.VOICE, true));
                have.add(id);
                added++;
            }
            // (2026-12-08) its voice pieces after the first, where the page timed them (seconds into the scene as drawn),
            // after its trim and speed; one that starts in a cut-off part is left out, one running past the scene's end stops there
            java.util.Set<String> pieces = new java.util.HashSet<>();   // (code review 2026-12-08 #22) only the pieces it has now
            for (Map<String, Object> pc : Util.maps(clips.get(i).get(Keys.VOICE_MORE))) pieces.add(Util.str(pc, Keys.AUDIO));
            for (Map<String, Object> x : Util.maps(clips.get(i).get(Keys.VOICE_TIMES))) {
                String pid = Util.str(x, Keys.AUDIO);
                if (!Store.AUDIO.containsKey(pid) || !pieces.contains(pid)) continue;
                double t = (Util.num(x, Keys.AT) - p.start()) / p.speed();
                if (t < 0 || t > len - 0.05) continue;
                tracks.add(Util.obj(Keys.ID, pid, Keys.VOLUME, voiceVolume, Keys.START, at + t, Keys.END, at + len, Keys.OFFSET, 0.0, Keys.LOOP, false, Keys.FADE_OUT, 0.05, Keys.VOICE, true));
                added++;
            }
            at += len;
        }
        if (added == 0) return audio;
        Map<String, Object> out = new java.util.LinkedHashMap<>(audio == null ? Util.obj(Keys.CLIP_VOLUME, 100.0) : audio);
        out.put(Keys.TRACKS, tracks);
        return out;
    }

    /**
     * Each scene's sound effects (its template's or its own SFX, timed by the page: clip.sfx_times [{audio, at, volume}],
     * seconds into the scene as drawn) placed at its scene in the joined video, after its trim and speed; one that falls
     * in a cut-off part is left out. Other tracks stay as they are.
     */
    public static Map<String, Object> withSfx(Map<String, Object> audio, List<Map<String, Object>> clips, List<VideoBuild.Part> parts) {
        List<Map<String, Object>> tracks = new ArrayList<>(Util.maps(audio == null ? null : audio.get(Keys.TRACKS)));
        double at = 0;
        int added = 0;
        for (int i = 0; i < clips.size() && i < parts.size(); i++) {
            VideoBuild.Part p = parts.get(i);
            double full = p.duration() > 0 ? p.duration() : Math.max(0.1, Probe.duration(p.src())), len = p.length(full);
            for (Map<String, Object> x : Util.maps(clips.get(i).get(Keys.SFX_TIMES))) {
                String id = Util.str(x, Keys.AUDIO);
                if (!Store.AUDIO.containsKey(id)) continue;
                double t = (Util.num(x, Keys.AT) - p.start()) / p.speed();   // in the scene as it's kept
                Map<String, Object> track = x.get(VideoKeys.SFX_SECS) instanceof Number ? lasting(id, x, t, len, p.speed()) : t < 0 || t > len - 0.05 ? null
                        : Util.obj(Keys.ID, id, Keys.VOLUME, x.get(Keys.VOLUME) == null ? 100.0 : Util.num(x, Keys.VOLUME), Keys.START, t, Keys.OFFSET, 0.0, Keys.LOOP, false, Keys.FADE_OUT, 0.05, Keys.SFX, true);
                if (track == null) continue;
                if (track.get(Keys.END) instanceof Number) track.put(Keys.END, at + Util.num(track, Keys.END));
                track.put(Keys.START, at + Util.num(track, Keys.START));
                tracks.add(track);
                added++;
            }
            at += len;
        }
        if (added == 0) return audio;
        Map<String, Object> out = new java.util.LinkedHashMap<>(audio == null ? Util.obj(Keys.CLIP_VOLUME, 100.0) : audio);
        out.put(Keys.TRACKS, tracks);
        return out;
    }

    /** (2026-12-28) Softer ends of a looping sound (fire, a long walk) than of one played once. */
    static final double LOOP_FADE_IN = 0.15, LOOP_FADE_OUT = 0.3, ONCE_FADE_OUT = 0.15;

    /**
     * (2026-12-28) A 3D scene's sound that says how long it plays (secs, in the scene's seconds as drawn): it stops when its step does, and one that
     * loops (loop: true) goes round for that long with soft ends. t: where it starts in the scene as kept (below 0: its start was trimmed off; a loop then
     * starts at 0, that much further in, and a sound played once is left out). START and END are in the kept scene, or null when none of it is kept.
     */
    static Map<String, Object> lasting(String id, Map<String, Object> x, double t, double len, double speed) {
        boolean loop = Boolean.TRUE.equals(x.get(Keys.LOOP));
        double secs = Util.num(x, VideoKeys.SFX_SECS) / speed, skip = Util.num(x, VideoKeys.SFX_SKIP), start = t, end = Math.min(t + secs, len);
        if (t < 0) { if (!loop) return null; skip += -t; start = 0; }
        if (start > len - 0.05 || end - start < 0.1) return null;
        return Util.obj(Keys.ID, id, Keys.VOLUME, x.get(Keys.VOLUME) == null ? 100.0 : Util.num(x, Keys.VOLUME), Keys.START, start, Keys.END, end, Keys.OFFSET, skip, Keys.LOOP, loop,
                Keys.FADE_IN, loop ? LOOP_FADE_IN : 0.0, Keys.FADE_OUT, loop ? LOOP_FADE_OUT : ONCE_FADE_OUT, Keys.SFX, true);
    }

    /** What an equaliser's filters may hold (they go into the filter text as they are), as AddOns.Equaliser promises. */
    private static final String EQ_TEXT = "[a-z0-9=:.,_|-]{1,2000}";

    /** (2026-12-18) The ffmpeg filters of a video's equaliser (its settings as they apply, Records.effective), or null: off,
     *  or the voice studio add-on isn't installed (kept, not applied). Also used by the film editor's export. */
    public static String equaliserFilters(Map<String, Object> eff) {
        String id = Util.str(eff, Keys.EQUALISER);
        if (id.isEmpty() || "off".equals(id)) return null;
        pixelstudios.addons.AddOns.Equaliser eq = pixelstudios.addons.AddOns.as("voice-studio", pixelstudios.addons.AddOns.Equaliser.class);
        return eq == null ? null : eq.filters(id);
    }

    /** (2026-12-18) Auto-ducking: the filter that lowers the music under the voice, or null (off, or the voice studio add-on
     *  isn't installed: kept, not applied). */
    public static String duckingFilter(Map<String, Object> eff) {
        if (!"on".equals(Util.str(eff, Keys.AUTO_DUCKING))) return null;
        pixelstudios.addons.AddOns.Equaliser eq = pixelstudios.addons.AddOns.as("voice-studio", pixelstudios.addons.AddOns.Equaliser.class);
        String f = eq == null ? null : eq.ducking();
        return f != null && f.matches(EQ_TEXT) ? f : null;
    }

    /**
     * The extra inputs and filter text that mix a video's tracks into its sound: [a] (the joined clips' sound) becomes
     * [aout]. Returns null when there's nothing to add.
     */
    static String mix(Map<String, Object> audio, double total, List<String> inputs, int next) {
        if (audio == null) return null;
        List<Map<String, Object>> ts = new ArrayList<>();
        for (Map<String, Object> t : Util.maps(audio.get(Keys.TRACKS))) if (Store.AUDIO.containsKey(Util.str(t, Keys.ID))) ts.add(t);
        double cv = audio.get(Keys.CLIP_VOLUME) == null ? 100 : Util.num(audio, Keys.CLIP_VOLUME);
        String eq = Util.str(audio, Keys.EQUALISER_FILTERS);   // (2026-12-18) the video's equaliser (the voice studio's filters)
        if (!eq.matches(EQ_TEXT)) eq = "";
        if (ts.isEmpty() && cv == 100 && !"normal".equals(Util.str(audio, Keys.LOUDNESS)) && eq.isEmpty()) return null;
        StringBuilder f = new StringBuilder(String.format(Locale.ROOT, "[a]volume=%.2f[a0];", cv / 100));
        StringBuilder mixIn = new StringBuilder("[a0]");
        String duck = Util.str(audio, Keys.DUCKING_FILTERS);   // (2026-12-18) auto-ducking: the music lowered under the voices
        if (!duck.matches(EQ_TEXT)) duck = "";
        boolean keyOnly = Util.truthy(audio, Keys.DUCK_KEY_ONLY);   // (2026-12-18) the video checks' music alone: the voices only lower it
        List<String> voices = new ArrayList<>(), music = new ArrayList<>();
        // (2026-12-24, found by a test that failed now and then: about 1 mix in 15 lost its music once the voice had ended) with
        // ducking on, every track is padded with silence past the video's end, so none ends while another still plays
        String pad = String.format(Locale.ROOT, ",apad=whole_dur=%.3f", total + 2);
        int k = 0;
        for (Map<String, Object> t : ts) {
            Path file = Config.ud().resolve(Util.str(Store.AUDIO.get(Util.str(t, Keys.ID)), Keys.FILE));
            if (Util.truthy(t, Keys.LOOP)) inputs.addAll(List.of("-stream_loop", "-1"));
            inputs.addAll(List.of("-i", file.toString()));
            long delay = Math.round(Util.num(t, Keys.START) * 1000);
            double vol = t.get(Keys.VOLUME) == null ? 100 : Util.num(t, Keys.VOLUME);
            // how long it plays: until its end time, else to the end of the video; fades at both ends of that
            double len = Util.num(t, Keys.END) > Util.num(t, Keys.START) ? Util.num(t, Keys.END) - Util.num(t, Keys.START) : Math.max(0.2, total - Util.num(t, Keys.START));
            double fi = Math.min(Util.num(t, Keys.FADE_IN), len / 2), fo = Math.min(Util.num(t, Keys.FADE_OUT), len / 2);
            String fades = (fi > 0 ? String.format(Locale.ROOT, ",afade=t=in:st=0:d=%.2f", fi) : "")
                    + (fo > 0 ? String.format(Locale.ROOT, ",afade=t=out:st=%.3f:d=%.2f", len - fo, fo) : "");
            f.append(String.format(Locale.ROOT, "[%d:a:0]atrim=start=%.3f,asetpts=PTS-STARTPTS,atrim=duration=%.3f,aresample=44100,aformat=sample_fmts=fltp:channel_layouts=stereo,volume=%.2f%s%s,adelay=%d|%d%s[t%d];",
                    next + k, Util.num(t, Keys.OFFSET), len, vol / 100, duck.isEmpty() ? SceneMusic.quieter(t) : "", fades, delay, delay, duck.isEmpty() ? "" : pad, k));
            String label = "[t" + k + "]";
            if (keyOnly && duck.isEmpty() && Util.truthy(t, Keys.VOICE)) f.append(label).append("anullsink;");
            else if (!duck.isEmpty() && Util.truthy(t, Keys.VOICE)) voices.add(label);
            else if (!duck.isEmpty() && !Util.truthy(t, Keys.SFX) && !(Util.truthy(t, VideoKeys.CARD) && !Util.truthy(t, VideoKeys.CARD_DUCK))) music.add(label);   // (a card may say its music stays as loud)
            else mixIn.append(label);
            k++;
        }
        int mixed = k + 1;
        if (!voices.isEmpty() && !music.isEmpty()) mixed = duckMusic(f, mixIn, voices, music, duck, k + 1, keyOnly);
        else if (keyOnly) { voices.forEach((v) -> f.append(v).append("anullsink;")); music.forEach(mixIn::append); mixed = k + 1 - voices.size(); }
        else { voices.forEach(mixIn::append); music.forEach(mixIn::append); }   // nothing to duck under (no voice, or no music)
        double fade = Math.max(0, total - 1);
        // (2026-12-02) levelled to about -16 LUFS when the video asks for it; always a limiter at -1 dB last, so a raised voice
        // plus effects can't clip
        String level = (eq.isEmpty() ? "" : "," + eq) + ("normal".equals(Util.str(audio, Keys.LOUDNESS)) ? ",loudnorm=I=-16:TP=-1.5:LRA=11,aresample=44100" : "");   // the equaliser before the levelling
        f.append(mixIn).append(String.format(Locale.ROOT, "amix=inputs=%d:duration=first:normalize=0%s,alimiter=limit=0.891:level=false,afade=t=out:st=%.3f:d=1[aout]", mixed, level, fade));
        return f.toString();
    }

    /**
     * (2026-12-18) Auto-ducking: the voices mixed into one, which goes into the final mix and also drives the add-on's filter
     * (padded with silence, so it never ends before the music); the music mixed into one and lowered by it. Returns how many
     * inputs the final mix now has (the clips' sound, the other tracks, the voices, the lowered music). keyOnly (the video checks
     * measuring the music alone): the voices only lower the music and are not heard.
     */
    static int duckMusic(StringBuilder f, StringBuilder mixIn, List<String> voices, List<String> music, String duck, int inputsBefore, boolean keyOnly) {
        f.append(String.join("", voices)).append(voices.size() > 1 ? String.format(Locale.ROOT, "amix=inputs=%d:duration=longest:normalize=0,", voices.size()) : "anull,").append("asplit=2[vx][vsc];");
        f.append("[vsc]apad[vkey];");
        f.append(String.join("", music)).append(music.size() > 1 ? String.format(Locale.ROOT, "amix=inputs=%d:duration=longest:normalize=0[mu];", music.size()) : "anull[mu];");
        f.append("[mu][vkey]").append(duck).append("[mud];");
        if (keyOnly) { f.append("[vx]anullsink;"); mixIn.append("[mud]"); return inputsBefore - voices.size() - music.size() + 1; }
        mixIn.append("[vx][mud]");
        return inputsBefore - voices.size() - music.size() + 2;
    }
}
