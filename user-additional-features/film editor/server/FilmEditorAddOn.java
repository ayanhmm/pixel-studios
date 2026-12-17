package pixelstudios.addons.filmeditor;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.addons.AddOns;
import pixelstudios.addons.filmeditor.dao.FilmDao;
import pixelstudios.addons.filmeditor.service.ReelEditServiceImpl;
import pixelstudios.addons.filmeditor.service.ReelExportServiceImpl;
import pixelstudios.addons.filmeditor.service.FilmProjectServiceImpl;
import pixelstudios.addons.filmeditor.service.FilmFileServiceImpl;
import pixelstudios.addons.filmeditor.web.FilmRoutes;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The film editor as an add-on (2026-12-08): its routes, its uploads, and the folder its files are served from. */
public final class FilmEditorAddOn implements AddOns.Server {
    private final FilmRoutes routes = new FilmRoutes(new ReelEditServiceImpl(), new ReelExportServiceImpl(), new FilmProjectServiceImpl(), new FilmFileServiceImpl());

    public FilmEditorAddOn() {}

    @Override public Response route(Request q) throws Exception { return routes.route(q); }

    @Override public boolean isUpload(String method, List<String> parts) {
        return method.equals("POST") && parts.size() == 2 && parts.get(0).equals("film-editor") && parts.get(1).equals("media");   // a file brought in
    }

    /** Files brought in, stills and exports of its own projects (user-data/film-editor/). */
    /** A video's uploads and frames (film-editor/video-<rid>) go into Recently deleted with the video. */
    @Override public List<Path> reelFiles(Map<String, Object> reel) { return List.of(FilmDao.space("video-" + Util.str(reel, Keys.ID))); }

    @Override public Map<String, Path> served() {
        Map<String, Path> m = new LinkedHashMap<>();
        for (String e : List.of(".mp4", ".mov", ".webm", ".m4v", ".mp3", ".m4a", ".wav", ".aac", ".ogg", ".flac", ".png", ".jpg", ".jpeg", ".webp")) m.put(e, FilmDao.home());
        return m;
    }
}
