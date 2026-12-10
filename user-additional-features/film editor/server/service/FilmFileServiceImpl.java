package pixelstudios.addons.filmeditor.service;

import pixelstudios.util.Keys;
import pixelstudios.util.U;
import pixelstudios.util.Probe;
import pixelstudios.util.FileTypes;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.catalog.Library;
import pixelstudios.store.Store;
import pixelstudios.videos.Media;
import pixelstudios.addons.filmeditor.api.FilmEditorKeys;
import pixelstudios.addons.filmeditor.api.FilmLimits;
import pixelstudios.addons.filmeditor.api.FilmScene;
import pixelstudios.addons.filmeditor.api.PieceSource;
import pixelstudios.addons.filmeditor.api.FilmFileService;
import pixelstudios.addons.filmeditor.dao.FilmDao;
import pixelstudios.addons.filmeditor.export.FilmExportJob;
import pixelstudios.addons.filmeditor.reel.FilmReelDocument;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Files brought in, and stills. */
public final class FilmFileServiceImpl implements FilmFileService {
    // ------------------------------------------------------------ files brought in, stills
    /** Which folder a request's things go in: a project's, or a studio video's ("video-<rid>"). */
    private static String spaceOf(Map<String, String> query, Map<String, Object> body) {
        String rid = query.containsKey(Keys.REEL) ? query.get(Keys.REEL) : U.str(body, Keys.REEL), pid = query.containsKey(Keys.PROJECT) ? query.get(Keys.PROJECT) : U.str(body, Keys.PROJECT);
        if (!pid.isEmpty()) return pid.matches("fp-[0-9a-f]{6}") && Files.isRegularFile(FilmDao.projectFile(pid)) ? pid : null;
        synchronized (Store.LOCK) { return Store.REELS.containsKey(rid) ? "video-" + rid : null; }
    }

    @Override public Resp upload(Req q) throws IOException {
        try {
            String sp = spaceOf(q.query(), U.obj());
            if (sp == null) return Resp.err(404, "Open a project or a video first.");
            if (q.upload() == null) return Resp.err(400, "Send a file.");
            String ext = FileTypes.ext(Path.of(q.filename()));
            String kind = FileTypes.VIDEO_EXT.contains(ext) ? "video" : Library.AUDIO_EXT.contains(ext) ? "audio" : FilmLimits.IMAGE_EXT.contains(ext) ? "image" : null;
            if (kind == null) return Resp.err(400, "Bring in a video (mp4, mov, webm, m4v), a sound (mp3, m4a, wav, aac, ogg, flac) or a picture (png, jpg, webp).");
            Path dir = FilmDao.media(sp);
            Files.createDirectories(dir);
            String id = "m-" + U.hex(3);
            Path dst = dir.resolve(id + ext);
            Files.move(q.upload(), dst, StandardCopyOption.REPLACE_EXISTING);
            double d = kind.equals("image") ? 0 : Probe.duration(dst);
            if (!kind.equals("image") && d <= 0) { U.deleteQuietly(dst); return Resp.err(400, "That file couldn't be read as " + kind + "."); }
            String name = U.cut(U.stem(Path.of(q.filename()).getFileName().toString()), 80);
            return Resp.ok(U.obj(Keys.MEDIA, U.obj(Keys.ID, id, Keys.FILE, dst.getFileName().toString(), Keys.NAME, name, Keys.KIND, kind, Keys.DURATION, U.round3(d), Keys.SOUND, !kind.equals("image") && Media.hasAudio(dst)), Keys.URL, FilmDao.url(dst)));
        } finally { if (q.upload() != null) U.deleteQuietly(q.upload()); }
    }

    @Override public Resp frame(Map<String, Object> body) throws IOException {
        String sp = spaceOf(Map.of(), body);
        if (sp == null) return Resp.err(404, "Open a project or a video first.");
        Map<String, Object> it = U.obj(Keys.SRC, U.map(body.get(Keys.SRC)));
        PieceSource s;
        Map<String, Object> doc = sp.startsWith("fp-") ? FilmDao.read(FilmDao.projectFile(sp)) : U.obj();
        if (sp.startsWith("video-")) synchronized (Store.LOCK) {   // (code review 2026-12-08 #15) its files brought in are in its own edit list
            Map<String, Object> reel = Store.REELS.get(sp.substring(6));
            if (reel != null && Files.isRegularFile(FilmDao.reelDoc(reel))) doc = FilmDao.read(FilmDao.reelDoc(reel));
        }
        if (sp.startsWith("video-") && U.map(body.get(Keys.SRC)).containsKey(Keys.SCENE)) {
            Map<String, Path> files = new LinkedHashMap<>();
            for (FilmScene x : FilmReelDocument.scenes(sp.substring(6))) files.put(x.cid(), x.file());
            synchronized (Store.LOCK) { s = FilmExportJob.resolve(doc, it, sp, files); }
        } else synchronized (Store.LOCK) { s = FilmExportJob.resolve(doc, it, sp, Map.of()); }
        if (s == null || !Files.isRegularFile(s.file())) return Resp.err(404, "That piece's file isn't there.");
        Path dir = FilmDao.frames(sp);
        Files.createDirectories(dir);
        String name = "fr-" + U.hex(4) + ".png";
        Path dst = dir.resolve(name);
        double t = Math.max(0, U.num(body, FilmEditorKeys.T));
        U.Run r = s.picture() ? U.run(List.of("ffmpeg", "-y", "-v", "error", "-i", s.file().toString(), "-frames:v", "1", dst.toString()), null)
                : U.run(List.of("ffmpeg", "-y", "-v", "error", "-ss", FilmExportJob.f3(t), "-i", s.file().toString(), "-frames:v", "1", dst.toString()), null);
        if (r.code() != 0 || !Files.isRegularFile(dst)) return Resp.err(500, "Couldn't take a still there: " + U.tail(r.err(), 300));
        return Resp.ok(U.obj(Keys.FRAME, name, Keys.URL, FilmDao.url(dst)));
    }
}
