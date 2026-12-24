package pixelstudios.addons.filmeditor.service;

import pixelstudios.util.Desktop;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.util.Probe;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.store.Bin;
import pixelstudios.store.dao.UserData;
import pixelstudios.addons.filmeditor.api.FilmEditorKeys;
import pixelstudios.addons.filmeditor.api.FilmProgress;
import pixelstudios.addons.filmeditor.api.PieceSource;
import pixelstudios.addons.filmeditor.api.RenderJob;
import pixelstudios.addons.filmeditor.api.FilmProjectService;
import pixelstudios.addons.filmeditor.dao.FilmDao;
import pixelstudios.addons.filmeditor.validation.FilmDocumentCheck;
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
            out.add(Util.obj(Keys.ID, d.getFileName().toString(), Keys.NAME, Util.str(doc, Keys.NAME), Keys.W, doc.get(Keys.W), Keys.H, doc.get(Keys.H), Keys.ITEMS, Util.list(doc.get(Keys.ITEMS)).size(), Keys.CHANGED, Util.str(doc, Keys.CHANGED), Keys.CREATED, created(d)));
        }
        out.sort((a, b) -> Util.str(Util.map(b), Keys.CHANGED).compareTo(Util.str(Util.map(a), Keys.CHANGED)));
        return out;
    }

    /** (2026-12-19) When a project was made, for its card's Created time and the Sort: its folder's own time (projects never
     *  stored one; nothing in project.json changes). */
    private static String created(Path dir) {
        try { return Util.stamp(Files.readAttributes(dir, java.nio.file.attribute.BasicFileAttributes.class).creationTime().toMillis()); }
        catch (IOException e) { return ""; }
    }

    private static final Map<String, int[]> RATIOS = Map.of("vertical", new int[]{1080, 1920}, "landscape", new int[]{1920, 1080}, "square", new int[]{1080, 1080}, "portrait", new int[]{1080, 1350});

    @Override public Response create(Map<String, Object> body) {
        String name = Util.str(body, Keys.NAME).strip();
        if (name.isEmpty() || name.length() > 120) return Response.err(400, "Give it a name (at most 120 characters).");
        int[] wh = RATIOS.get(Util.str(body, FilmEditorKeys.RATIO).isEmpty() ? "vertical" : Util.str(body, FilmEditorKeys.RATIO));
        if (wh == null) return Response.err(400, "ratio is vertical, landscape, square or portrait.");
        String id = Util.newId("fp");
        Map<String, Object> doc = Util.obj(Keys.NAME, name, Keys.W, wh[0], Keys.H, wh[1], FilmEditorKeys.END_FADE, 0.0,
                Keys.TRACKS, List.of(FilmTracks.track("v2", "video", "Overlay"), FilmTracks.track("v1", "video", "Video"), FilmTracks.track("a1", "audio", "Sound 1"), FilmTracks.track("a2", "audio", "Sound 2"), FilmTracks.track("a3", "audio", "Music")),
                Keys.ITEMS, List.of(), Keys.MEDIA, List.of(), Keys.CHANGED, Util.stamp());
        FilmDao.write(FilmDao.projectFile(id), doc);
        return Response.ok(Util.obj(Keys.ID, id, Keys.DOC, doc));
    }

    @Override public Response open(String id) {
        Path f = FilmDao.projectFile(id);
        if (!Files.isRegularFile(f)) return Response.err(404, "No such project.");
        Map<String, Object> doc = FilmDao.read(f);
        List<Object> notes = new ArrayList<>();
        for (Map<String, Object> x : Util.maps(doc.get(Keys.MEDIA)))
            if (!Files.isRegularFile(FilmDao.media(id).resolve(Util.str(x, Keys.FILE)))) notes.add("“" + Util.str(x, Keys.NAME) + "” isn't in its folder any more.");
        Map<String, Object> urls = new LinkedHashMap<>();
        for (Map<String, Object> x : Util.maps(doc.get(Keys.MEDIA))) urls.put(Util.str(x, Keys.ID), FilmDao.url(FilmDao.media(id).resolve(Util.str(x, Keys.FILE))));
        synchronized (Store.LOCK) { return Response.ok(Util.obj(Keys.ID, id, Keys.DOC, doc, Keys.NOTES, notes, FilmEditorKeys.MEDIA_URLS, urls, Keys.CATALOG, FilmReelFollow.catalog(doc), FilmEditorKeys.SPACE, id)); }
    }

    @Override public Response save(String id, Map<String, Object> body) {
        if (!Files.isRegularFile(FilmDao.projectFile(id))) return Response.err(404, "No such project.");
        Map<String, Object> doc = Util.map(body.get(Keys.DOC));
        synchronized (Store.LOCK) {
            String bad = FilmDocumentCheck.error(doc, id, false);
            if (bad != null) return Response.err(400, bad);
        }
        FilmTracks.untangle(doc);   // (2026-12-08)
        Map<String, Object> out = FilmDocumentCheck.clean(doc);
        out.put(Keys.CHANGED, Util.stamp());
        FilmDao.write(FilmDao.projectFile(id), out);
        return Response.ok(Util.obj(Keys.SAVED, true));
    }

    @Override public Response delete(String id) {
        if (!Files.isDirectory(FilmDao.space(id))) return Response.err(404, "No such project.");
        String name = Util.str(FilmDao.read(FilmDao.projectFile(id)), Keys.NAME);
        synchronized (Store.LOCK) { Bin.put(Keys.FILE, "Film editor project “" + name + "”", List.of(FilmDao.space(id)), Util.obj()); }
        return Response.ok(Util.obj(Keys.DELETED, id));
    }

    @Override public Response export(String id, Map<String, Object> body) throws IOException {
        Path f = FilmDao.projectFile(id);
        if (!Files.isRegularFile(f)) return Response.err(404, "No such project.");
        String key = "project:" + id;
        if (!FilmProgress.claim(key)) return Response.err(409, "It's already exporting.");
        try { return export(id, body, f, key); } finally { FilmProgress.release(key); }
    }

    private Response export(String id, Map<String, Object> body, Path f, String key) throws IOException {
        Map<String, Object> doc = FilmDao.read(f);
        Path dir = FilmDao.exports(id);
        Files.createDirectories(dir);
        Path out = dir.resolve(Util.slug(Util.str(doc, Keys.NAME), "film") + "-" + Util.stamp().replace(":", "").substring(0, 17) + "-" + Util.hex(2) + ".mp4"); // seconds and a random tail, so two exports never share a name
        Path tmp = dir.resolve(".making-" + Util.hex(3) + ".mp4");
        Map<String, PieceSource> srcs;
        synchronized (Store.LOCK) {
            String bad = FilmDocumentCheck.error(doc, id, false);
            if (bad != null) return Response.err(400, bad);
            srcs = FilmExportJob.sources(doc, id, Map.of());
        }
        RenderJob job;
        try { job = FilmExportJob.job(doc, srcs, tmp); } catch (IllegalArgumentException e) { return Response.err(400, e.getMessage()); } catch (java.io.UncheckedIOException e) { return Response.err(500, "A shape couldn't be made: " + e.getMessage()); }
        FilmProgress.put(key, Util.obj(Keys.STATE, "working", Keys.NOW, "Exporting", Keys.PERCENT, 0.0));
        try { FilmRender.run(job, key); }
        catch (RuntimeException e) { Util.deleteQuietly(tmp); return Response.err(500, "The export failed: " + e.getMessage()); }
        finally { FilmProgress.remove(key); }
        try { Files.move(tmp, out); } // never replace an earlier export
        catch (IOException e) { Util.deleteQuietly(tmp); throw e; }
        if (Util.truthy(body, Keys.REVEAL)) Desktop.show(out);
        return Response.ok(warned(Util.obj(Keys.FILE, UserData.relative(out), Keys.URL, FilmDao.url(out), Keys.DURATION, Probe.duration(out)), FilmExportJob.leftOut(doc, srcs)));
    }

    static Map<String, Object> warned(Map<String, Object> answer, String warning) { if (warning != null) answer.put(Keys.WARNING, warning); return answer; }
}
