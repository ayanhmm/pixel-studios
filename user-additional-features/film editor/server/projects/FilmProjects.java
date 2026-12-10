package pixelstudios.addons.filmeditor.projects;

import pixelstudios.store.dao.UserData;
import pixelstudios.util.Probe;
import pixelstudios.http.Resp;
import pixelstudios.addons.filmeditor.FilmEditor;
import pixelstudios.addons.filmeditor.export.FilmExport;
import pixelstudios.addons.filmeditor.export.FilmExportJob;
import pixelstudios.addons.filmeditor.reel.FilmReelDocument;
import pixelstudios.addons.filmeditor.reel.FilmReelOpenSave;
import pixelstudios.addons.filmeditor.validation.FilmDocCheck;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.StoreFiles;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The editor's own projects (not tied to a studio video). */
public final class FilmProjects {
    // ------------------------------------------------------------ projects of its own
    static Path projectFile(String id) { return FilmEditor.space(id).resolve("project.json"); }

    public static List<Object> projects() throws IOException {
        List<Object> out = new ArrayList<>();
        if (!Files.isDirectory(FilmEditor.home())) return out;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(FilmEditor.home(), "fp-*")) {
            for (Path d : ds) {
                Path f = d.resolve("project.json");
                if (!Files.isRegularFile(f)) continue;
                Map<String, Object> doc = StoreFiles.readJson(f);
                out.add(U.obj("id", d.getFileName().toString(), "name", U.str(doc, "name"), "w", doc.get("w"), "h", doc.get("h"), "items", U.list(doc.get("items")).size(), "changed", U.str(doc, "changed")));
            }
        }
        out.sort((a, b) -> U.str(U.map(b), "changed").compareTo(U.str(U.map(a), "changed")));
        return out;
    }

    static final Map<String, int[]> RATIOS = Map.of("vertical", new int[]{1080, 1920}, "landscape", new int[]{1920, 1080}, "square", new int[]{1080, 1080}, "portrait", new int[]{1080, 1350});

    public static Resp newProject(Map<String, Object> body) {
        String name = U.str(body, "name").strip();
        if (name.isEmpty() || name.length() > 120) return Resp.err(400, "Give it a name (at most 120 characters).");
        int[] wh = RATIOS.get(U.str(body, "ratio").isEmpty() ? "vertical" : U.str(body, "ratio"));
        if (wh == null) return Resp.err(400, "ratio is vertical, landscape, square or portrait.");
        String id = "fp-" + U.hex(3);
        Map<String, Object> doc = U.obj("name", name, "w", wh[0], "h", wh[1], "end_fade", 0.0,
                "tracks", List.of(FilmReelDocument.track("v2", "video", "Overlay"), FilmReelDocument.track("v1", "video", "Video"), FilmReelDocument.track("a1", "audio", "Sound 1"), FilmReelDocument.track("a2", "audio", "Sound 2"), FilmReelDocument.track("a3", "audio", "Music")),
                "items", List.of(), "media", List.of(), "changed", U.stamp());
        StoreFiles.writeJson(projectFile(id), doc);
        return Resp.ok(U.obj("id", id, "doc", doc));
    }

    public static Resp openProject(String id) {
        Path f = projectFile(id);
        if (!Files.isRegularFile(f)) return Resp.err(404, "No such project.");
        Map<String, Object> doc = StoreFiles.readJson(f);
        List<Object> notes = new ArrayList<>();
        for (Map<String, Object> x : U.maps(doc.get("media")))
            if (!Files.isRegularFile(FilmEditor.space(id).resolve("media").resolve(U.str(x, "file")))) notes.add("“" + U.str(x, "name") + "” isn't in its folder any more.");
        Map<String, Object> urls = new LinkedHashMap<>();
        for (Map<String, Object> x : U.maps(doc.get("media"))) urls.put(U.str(x, "id"), FilmEditor.url(FilmEditor.space(id).resolve("media").resolve(U.str(x, "file"))));
        synchronized (Store.LOCK) { return Resp.ok(U.obj("id", id, "doc", doc, "notes", notes, "media_urls", urls, "catalog", FilmReelOpenSave.catalog(doc), "space", id)); }
    }

    public static Resp saveProject(String id, Map<String, Object> body) {
        if (!Files.isRegularFile(projectFile(id))) return Resp.err(404, "No such project.");
        Map<String, Object> doc = U.map(body.get("doc"));
        synchronized (Store.LOCK) {
            String bad = FilmDocCheck.error(doc, id, false);
            if (bad != null) return Resp.err(400, bad);
        }
        FilmReelDocument.untangle(doc);   // (2026-12-08)
        Map<String, Object> out = FilmDocCheck.clean(doc);
        out.put("changed", U.stamp());
        StoreFiles.writeJson(projectFile(id), out);
        return Resp.ok(U.obj("saved", true));
    }

    public static Resp deleteProject(String id) {
        if (!Files.isDirectory(FilmEditor.space(id))) return Resp.err(404, "No such project.");
        String name = U.str(StoreFiles.readJson(projectFile(id)), "name");
        synchronized (Store.LOCK) { Bin.put("file", "Film editor project “" + name + "”", List.of(FilmEditor.space(id)), U.obj()); }
        return Resp.ok(U.obj("deleted", id));
    }

    public static Resp exportProject(String id, Map<String, Object> body) throws IOException {
        Path f = projectFile(id);
        if (!Files.isRegularFile(f)) return Resp.err(404, "No such project.");
        String key = "project:" + id;
        if (!FilmEditor.BUSY.add(key)) return Resp.err(409, "It's already exporting.");
        try { return exportProject(id, body, f, key); } finally { FilmEditor.BUSY.remove(key); }
    }

    static Resp exportProject(String id, Map<String, Object> body, Path f, String key) throws IOException {
        Map<String, Object> doc = StoreFiles.readJson(f);
        Path dir = FilmEditor.space(id).resolve("exports");
        Files.createDirectories(dir);
        Path out = dir.resolve(U.slug(U.str(doc, "name"), "film") + "-" + U.stamp().replace(":", "").replace("+", "_").substring(0, 15) + ".mp4");
        Path tmp = dir.resolve(".making-" + U.hex(3) + ".mp4");
        Map<String, FilmExportJob.Src> srcs;
        synchronized (Store.LOCK) {
            String bad = FilmDocCheck.error(doc, id, false);
            if (bad != null) return Resp.err(400, bad);
            srcs = FilmExportJob.sources(doc, id, Map.of());
        }
        FilmExportJob.Job job;
        try { job = FilmExportJob.job(doc, srcs, tmp); } catch (IllegalArgumentException e) { return Resp.err(400, e.getMessage()); } catch (java.io.UncheckedIOException e) { return Resp.err(500, "A shape couldn't be made: " + e.getMessage()); }
        FilmEditor.PROGRESS.put(key, U.obj("state", "working", "now", "Exporting", "percent", 0.0));
        try { FilmExport.run(job, key); }
        catch (RuntimeException e) { U.deleteQuietly(tmp); return Resp.err(500, "The export failed: " + e.getMessage()); }
        finally { FilmEditor.PROGRESS.remove(key); }
        Files.move(tmp, out, StandardCopyOption.REPLACE_EXISTING);
        if (U.truthy(body, "reveal")) U.run("open", "-R", out.toString());
        return Resp.ok(warned(U.obj("file", UserData.relative(out), "url", FilmEditor.url(out), "duration", Probe.duration(out)), FilmExportJob.leftOut(doc, srcs)));
    }

    public static Map<String, Object> warned(Map<String, Object> answer, String warning) { if (warning != null) answer.put("warning", warning); return answer; }
}
