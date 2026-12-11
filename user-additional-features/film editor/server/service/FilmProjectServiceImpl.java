package pixelstudios.addons.filmeditor.service;

import pixelstudios.util.Keys;
import pixelstudios.util.U;
import pixelstudios.util.Probe;
import pixelstudios.http.Resp;
import pixelstudios.store.Store;
import pixelstudios.store.Bin;
import pixelstudios.store.dao.UserData;
import pixelstudios.addons.filmeditor.api.FilmEditorKeys;
import pixelstudios.addons.filmeditor.api.FilmProgress;
import pixelstudios.addons.filmeditor.api.PieceSource;
import pixelstudios.addons.filmeditor.api.RenderJob;
import pixelstudios.addons.filmeditor.api.FilmProjectService;
import pixelstudios.addons.filmeditor.dao.FilmDao;
import pixelstudios.addons.filmeditor.validation.FilmDocCheck;
import pixelstudios.addons.filmeditor.export.FilmExportJob;
import pixelstudios.addons.filmeditor.export.FilmRender;
import pixelstudios.addons.filmeditor.reel.FilmTracks;
import pixelstudios.addons.filmeditor.reel.FilmReelFollow;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The editor's own projects (not tied to a studio video). */
public final class FilmProjectServiceImpl implements FilmProjectService {
    // ------------------------------------------------------------ projects of its own
    @Override public List<Object> projects() throws IOException {
        List<Object> out = new ArrayList<>();
        for (Path d : FilmDao.projectDirs()) {
            Path f = d.resolve("project.json");
            if (!Files.isRegularFile(f)) continue;
            Map<String, Object> doc = FilmDao.read(f);
            out.add(U.obj(Keys.ID, d.getFileName().toString(), Keys.NAME, U.str(doc, Keys.NAME), Keys.W, doc.get(Keys.W), Keys.H, doc.get(Keys.H), Keys.ITEMS, U.list(doc.get(Keys.ITEMS)).size(), Keys.CHANGED, U.str(doc, Keys.CHANGED)));
        }
        out.sort((a, b) -> U.str(U.map(b), Keys.CHANGED).compareTo(U.str(U.map(a), Keys.CHANGED)));
        return out;
    }

    private static final Map<String, int[]> RATIOS = Map.of("vertical", new int[]{1080, 1920}, "landscape", new int[]{1920, 1080}, "square", new int[]{1080, 1080}, "portrait", new int[]{1080, 1350});

    @Override public Resp create(Map<String, Object> body) {
        String name = U.str(body, Keys.NAME).strip();
        if (name.isEmpty() || name.length() > 120) return Resp.err(400, "Give it a name (at most 120 characters).");
        int[] wh = RATIOS.get(U.str(body, FilmEditorKeys.RATIO).isEmpty() ? "vertical" : U.str(body, FilmEditorKeys.RATIO));
        if (wh == null) return Resp.err(400, "ratio is vertical, landscape, square or portrait.");
        String id = "fp-" + U.hex(3);
        Map<String, Object> doc = U.obj(Keys.NAME, name, Keys.W, wh[0], Keys.H, wh[1], FilmEditorKeys.END_FADE, 0.0,
                Keys.TRACKS, List.of(FilmTracks.track("v2", "video", "Overlay"), FilmTracks.track("v1", "video", "Video"), FilmTracks.track("a1", "audio", "Sound 1"), FilmTracks.track("a2", "audio", "Sound 2"), FilmTracks.track("a3", "audio", "Music")),
                Keys.ITEMS, List.of(), Keys.MEDIA, List.of(), Keys.CHANGED, U.stamp());
        FilmDao.write(FilmDao.projectFile(id), doc);
        return Resp.ok(U.obj(Keys.ID, id, Keys.DOC, doc));
    }

    @Override public Resp open(String id) {
        Path f = FilmDao.projectFile(id);
        if (!Files.isRegularFile(f)) return Resp.err(404, "No such project.");
        Map<String, Object> doc = FilmDao.read(f);
        List<Object> notes = new ArrayList<>();
        for (Map<String, Object> x : U.maps(doc.get(Keys.MEDIA)))
            if (!Files.isRegularFile(FilmDao.media(id).resolve(U.str(x, Keys.FILE)))) notes.add("“" + U.str(x, Keys.NAME) + "” isn't in its folder any more.");
        Map<String, Object> urls = new LinkedHashMap<>();
        for (Map<String, Object> x : U.maps(doc.get(Keys.MEDIA))) urls.put(U.str(x, Keys.ID), FilmDao.url(FilmDao.media(id).resolve(U.str(x, Keys.FILE))));
        synchronized (Store.LOCK) { return Resp.ok(U.obj(Keys.ID, id, Keys.DOC, doc, Keys.NOTES, notes, FilmEditorKeys.MEDIA_URLS, urls, Keys.CATALOG, FilmReelFollow.catalog(doc), FilmEditorKeys.SPACE, id)); }
    }

    @Override public Resp save(String id, Map<String, Object> body) {
        if (!Files.isRegularFile(FilmDao.projectFile(id))) return Resp.err(404, "No such project.");
        Map<String, Object> doc = U.map(body.get(Keys.DOC));
        synchronized (Store.LOCK) {
            String bad = FilmDocCheck.error(doc, id, false);
            if (bad != null) return Resp.err(400, bad);
        }
        FilmTracks.untangle(doc);   // (2026-12-08)
        Map<String, Object> out = FilmDocCheck.clean(doc);
        out.put(Keys.CHANGED, U.stamp());
        FilmDao.write(FilmDao.projectFile(id), out);
        return Resp.ok(U.obj(Keys.SAVED, true));
    }

    @Override public Resp delete(String id) {
        if (!Files.isDirectory(FilmDao.space(id))) return Resp.err(404, "No such project.");
        String name = U.str(FilmDao.read(FilmDao.projectFile(id)), Keys.NAME);
        synchronized (Store.LOCK) { Bin.put(Keys.FILE, "Film editor project “" + name + "”", List.of(FilmDao.space(id)), U.obj()); }
        return Resp.ok(U.obj(Keys.DELETED, id));
    }

    @Override public Resp export(String id, Map<String, Object> body) throws IOException {
        Path f = FilmDao.projectFile(id);
        if (!Files.isRegularFile(f)) return Resp.err(404, "No such project.");
        String key = "project:" + id;
        if (!FilmProgress.claim(key)) return Resp.err(409, "It's already exporting.");
        try { return export(id, body, f, key); } finally { FilmProgress.release(key); }
    }

    private Resp export(String id, Map<String, Object> body, Path f, String key) throws IOException {
        Map<String, Object> doc = FilmDao.read(f);
        Path dir = FilmDao.exports(id);
        Files.createDirectories(dir);
        Path out = dir.resolve(U.slug(U.str(doc, Keys.NAME), "film") + "-" + U.stamp().replace(":", "").substring(0, 17) + "-" + U.hex(2) + ".mp4"); // seconds and a random tail, so two exports never share a name
        Path tmp = dir.resolve(".making-" + U.hex(3) + ".mp4");
        Map<String, PieceSource> srcs;
        synchronized (Store.LOCK) {
            String bad = FilmDocCheck.error(doc, id, false);
            if (bad != null) return Resp.err(400, bad);
            srcs = FilmExportJob.sources(doc, id, Map.of());
        }
        RenderJob job;
        try { job = FilmExportJob.job(doc, srcs, tmp); } catch (IllegalArgumentException e) { return Resp.err(400, e.getMessage()); } catch (java.io.UncheckedIOException e) { return Resp.err(500, "A shape couldn't be made: " + e.getMessage()); }
        FilmProgress.put(key, U.obj(Keys.STATE, "working", Keys.NOW, "Exporting", Keys.PERCENT, 0.0));
        try { FilmRender.run(job, key); }
        catch (RuntimeException e) { U.deleteQuietly(tmp); return Resp.err(500, "The export failed: " + e.getMessage()); }
        finally { FilmProgress.remove(key); }
        try { Files.move(tmp, out); } // never replace an earlier export
        catch (IOException e) { U.deleteQuietly(tmp); throw e; }
        if (U.truthy(body, Keys.REVEAL)) U.run("open", "-R", out.toString());
        return Resp.ok(warned(U.obj(Keys.FILE, UserData.relative(out), Keys.URL, FilmDao.url(out), Keys.DURATION, Probe.duration(out)), FilmExportJob.leftOut(doc, srcs)));
    }

    static Map<String, Object> warned(Map<String, Object> answer, String warning) { if (warning != null) answer.put(Keys.WARNING, warning); return answer; }
}
