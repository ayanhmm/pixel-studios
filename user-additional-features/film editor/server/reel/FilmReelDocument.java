package pixelstudios.addons.filmeditor.reel;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.util.Json;
import pixelstudios.util.Probe;
import pixelstudios.addons.AddOns;
import pixelstudios.catalog.Brand;
import pixelstudios.store.Store;
import pixelstudios.store.Records;
import pixelstudios.videos.Media;
import pixelstudios.videos.Model;
import pixelstudios.videos.VideoBuild;
import pixelstudios.videos.AudioMix;
import pixelstudios.videos.SceneMusic;
import pixelstudios.videos.api.VideoKeys;
import pixelstudios.config.Config;
import pixelstudios.addons.filmeditor.api.FilmEditorKeys;
import pixelstudios.addons.filmeditor.api.FilmProgress;
import pixelstudios.addons.filmeditor.api.FilmScene;
import pixelstudios.addons.filmeditor.dao.FilmDao;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A studio video's scenes and voices laid out as a timeline. */
public final class FilmReelDocument {
    // ------------------------------------------------------------ a studio video
    /** Every scene Compile would use, each made ready as a piece of its own (cached by what it's made from). */
    public static List<FilmScene> scenes(String rid) throws IOException {
        List<Map<String, Object>> clips;
        List<VideoBuild.Part> parts = new ArrayList<>();
        List<String> keys = new ArrayList<>();
        int[] wh;
        Path dir;
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) throw new IllegalArgumentException("That video isn't there any more.");
            Map<String, Object> project = Records.project(reel);
            wh = Model.SIZES.get(Records.projectFormat(project));
            dir = FilmDao.reelPieces(reel);
            clips = new ArrayList<>();
            for (Map<String, Object> c : ready(reel)) {
                clips.add(Json.copy(c));
                VideoBuild.Part pt = new VideoBuild.Part(Config.ud().resolve(Util.str(c, Keys.ORIGINAL)), Media.crop(project, reel, c), Util.num(c, Keys.DURATION), Brand.effective(project, reel, c), Util.map(c.get(Keys.EDIT)));
                parts.add(pt);
                keys.add(hash(Json.write(Util.obj(FilmEditorKeys.O, c.get(Keys.ORIGINAL), FilmEditorKeys.D, c.get(Keys.DURATION), FilmEditorKeys.C, pt.crop(), Keys.B, pt.brand(), FilmEditorKeys.E, pt.edit(), FilmEditorKeys.WH, wh[0] + "x" + wh[1], FilmEditorKeys.WM, AddOns.watermarks() != null))));
            }
        }
        Files.createDirectories(dir);
        List<FilmScene> out = new ArrayList<>();
        String pk = "reel:" + rid;
        boolean mine = false;   // its progress is shown only when nothing else (an export) is showing one, and only its own is removed
        try {
            for (int i = 0; i < clips.size(); i++) {
                Map<String, Object> c = clips.get(i);
                String cid = Util.str(c, Keys.ID);
                Path f = dir.resolve("scene-" + cid + "-" + keys.get(i) + ".mp4");
                if (!Files.isRegularFile(f)) {
                    Map<String, Object> pr = Util.obj(Keys.STATE, "working", Keys.NOW, "Getting scene " + (i + 1) + " of " + clips.size() + " ready", Keys.PERCENT, 100.0 * i / clips.size());
                    if (mine) FilmProgress.put(pk, pr); else mine = FilmProgress.putIfAbsent(pk, pr) == null;
                    Path tmp = dir.resolve(".scene-" + cid + "-" + Util.hex(3) + ".making.mp4");   // its own name: two at once don't share a file
                    VideoBuild.build(List.of(parts.get(i)), wh, tmp);
                    Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
                    try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "scene-" + cid + "-*.mp4")) {   // its older pieces
                        for (Path o : ds) if (!o.equals(f)) Util.deleteQuietly(o);
                    }
                }
                VideoBuild.Part pt = parts.get(i);
                double full = pt.duration() > 0 ? pt.duration() : Math.max(0.1, Probe.duration(pt.src()));
                out.add(new FilmScene(cid, Util.truthy(c, Keys.NAME) ? Util.str(c, Keys.NAME) : "Scene " + (i + 1), f, pt.length(full), Media.hasAudio(f)));
            }
        } finally { if (mine) FilmProgress.remove(pk); }
        return out;
    }

    public static List<Map<String, Object>> ready(Map<String, Object> reel) {   // as Builds.plan picks them
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> c : Util.maps(reel.get(Keys.CLIPS)))
            if (Util.str(c, Keys.STATUS).equals("ready") && Util.truthy(c, Keys.ORIGINAL) && !Util.truthy(Util.map(c.get(Keys.EDIT)), Keys.SKIP)) out.add(c);
        return out;
    }

    static String hash(String s) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < 5; i++) b.append(String.format("%02x", d[i]));
            return b.toString();
        } catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    /** The edit list as Compile lays the video out: the scenes one after another on Video, then voices, sound effects
     *  and music where Compile mixes them. Under the lock. */
    public static Map<String, Object> laidOut(Map<String, Object> reel, List<FilmScene> scenes) {
        Map<String, Object> project = Records.project(reel);
        int[] wh = Model.SIZES.get(Records.projectFormat(project));
        List<Map<String, Object>> ready = new ArrayList<>();
        List<VideoBuild.Part> parts = new ArrayList<>();
        for (Map<String, Object> c : ready(reel))
            for (FilmScene s : scenes) if (s.cid().equals(Util.str(c, Keys.ID))) {
                ready.add(c);
                parts.add(new VideoBuild.Part(Config.ud().resolve(Util.str(c, Keys.ORIGINAL)), Media.crop(project, reel, c), Util.num(c, Keys.DURATION), Brand.effective(project, reel, c), Util.map(c.get(Keys.EDIT))));
            }
        Map<String, Object> eff = Records.effective(project, reel);
        double voiceVol = eff.get(Keys.VOICE_VOLUME) instanceof Number n ? n.doubleValue() : 100;
        // (2026-12-08, owner: "film editor should show all the voices") the voices are put in here, every one (a voice
        // used twice is shown twice), with the pieces after a scene's own voice; the sound effects and music as Compile mixes them
        Map<String, Object> sound = AudioMix.withBackground(SceneMusic.withCards(AudioMix.withSfx(AudioMix.audioFor(project, reel), ready, parts), reel, ready, parts, false), reel);
        boolean cardDucks = Util.maps(sound == null ? null : sound.get(Keys.TRACKS)).stream().anyMatch(t -> Util.truthy(t, VideoKeys.CARD_DUCK));   // (2026-12-28) an Audio card's music, quieter under the voice
        double clipVol = sound == null || sound.get(Keys.CLIP_VOLUME) == null ? 100 : Util.num(sound, Keys.CLIP_VOLUME);
        Map<String, Object> music = FilmTracks.track("a3", "audio", "Music");
        // (2026-12-18) the video's auto-ducking: the Music track gets the film editor's own ducking (under the other sound), only
        // while the voice studio add-on applies it (core's hook gives its filter), so with the add-on absent the setting is kept, not applied
        if (cardDucks || AudioMix.duckingFilter(eff) != null) music.put(FilmEditorKeys.DUCK, true);
        List<Object> tracks = new ArrayList<>(List.of(FilmTracks.track("v2", "video", "Overlay"), FilmTracks.track("v1", "video", "Video"),
                FilmTracks.track("a1", "audio", "Voices"), FilmTracks.track("a2", "audio", "Sound effects"), music));
        List<Object> items = new ArrayList<>();
        double at = 0;
        Map<String, Double> starts = new HashMap<>();
        for (FilmScene s : scenes) {
            items.add(Util.obj(Keys.ID, "it-" + Util.hex(4), Keys.TRACK, "v1", Keys.SRC, Util.obj(Keys.SCENE, s.cid()), Keys.NAME, s.name(), Keys.AT, Util.round3(at), FilmEditorKeys.IN, 0.0, FilmEditorKeys.LEN, Util.round3(s.len()),
                    Keys.SPEED, 1.0, Keys.VOLUME, clipVol, Keys.FADE_IN, 0.0, Keys.FADE_OUT, 0.0, Keys.ROLE, "scene", FilmEditorKeys.SRC_LEN, Util.round3(s.len())));
            starts.put(s.cid(), at);
            at += s.len();
        }
        double total = at;
        List<Object> vseen = new ArrayList<>();
        for (FilmReelVoices.Voc v : AudioMix.scenesSilent(reel) ? List.<FilmReelVoices.Voc>of() : FilmReelVoices.voices(ready, parts)) {
            if (!v.fits()) continue;   // not seen yet: put in once it falls inside its scene
            vseen.add(v.key());
            Double s0 = starts.get(v.cid());
            if (s0 == null) continue;
            items.add(FilmReelVoices.voiceItem(v, s0 + v.t(), "a1", voiceVol));
        }
        for (Map<String, Object> t : Util.maps(sound == null ? null : sound.get(Keys.TRACKS))) {
            Map<String, Object> a = Store.AUDIO.get(Util.str(t, Keys.ID));
            if (a == null) continue;
            double dur = audioLen(a), start = Util.num(t, Keys.START), off = Util.num(t, Keys.OFFSET);
            boolean loop = Util.truthy(t, Keys.LOOP);
            double len = Util.num(t, Keys.END) > start ? Util.num(t, Keys.END) - start : total - start;
            if (!loop) len = Math.min(len, Math.max(0.1, dur - off));
            if (len < 0.05 || start >= total) continue;
            String tr = Util.truthy(t, Keys.VOICE) ? "a1" : Util.truthy(t, Keys.SFX) ? "a2" : "a3";
            items.add(Util.obj(Keys.ID, "it-" + Util.hex(4), Keys.TRACK, tr, Keys.SRC, Util.obj(Keys.AUDIO, Util.str(t, Keys.ID)), Keys.NAME, Util.str(a, Keys.NAME), Keys.AT, Util.round3(start), FilmEditorKeys.IN, Util.round3(off),
                    FilmEditorKeys.LEN, Util.round3(len), Keys.SPEED, 1.0, Keys.VOLUME, t.get(Keys.VOLUME) == null ? 100.0 : Util.num(t, Keys.VOLUME), Keys.FADE_IN, Util.round3(Util.num(t, Keys.FADE_IN)),
                    Keys.FADE_OUT, Util.round3(Util.num(t, Keys.FADE_OUT)), Keys.LOOP, loop, Keys.ROLE, tr.equals("a1") ? "voice" : tr.equals("a2") ? "sfx" : "music", FilmEditorKeys.SRC_LEN, Util.round3(dur)));
        }
        Map<String, Object> doc = Util.obj(Keys.NAME, Util.str(reel, Keys.TITLE), Keys.W, wh[0], Keys.H, wh[1], FilmEditorKeys.END_FADE, 1.0, Keys.TRACKS, tracks, Keys.ITEMS, items, Keys.MEDIA, new ArrayList<>());
        if (sound != null && "normal".equals(Util.str(sound, Keys.LOUDNESS))) doc.put(Keys.LOUDNESS, "normal");
        List<Object> seen = new ArrayList<>();
        for (FilmScene s : scenes) seen.add(s.cid());
        doc.put(FilmEditorKeys.SCENES_SEEN, seen);   // (2026-12-08) so a scene added later is pointed out once
        doc.put(FilmEditorKeys.VOICES_SEEN, vseen);   // … and a voice added later is put in once
        FilmTracks.untangle(doc);   // (2026-12-08) never two pieces at once on one track: voices that overlap go on another voice track
        return doc;
    }

    public static double audioLen(Map<String, Object> a) {
        return Util.num(a, Keys.DURATION) > 0 ? Util.num(a, Keys.DURATION) : Math.max(0.1, Probe.duration(Config.ud().resolve(Util.str(a, Keys.FILE))));
    }
}
