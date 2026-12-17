package pixelstudios.web;

import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.imports.api.ImportService;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/** Importing a video or a project from JSON, and exporting a video. */
public final class ImportRoutes {
    private static ImportService service;

    /** app.Main calls this before anything runs. */
    public static void use(ImportService service) {
        ImportRoutes.service = service;
    }

    /** GET /reels/&lt;rid&gt;/export; POST /reels/&lt;rid&gt;/import. */
    public static Response reel(Request q, Map<String, Object> reel, List<String> sub) throws IOException {
        if (sub.equals(List.of("export")) && q.method().equals("GET")) return service.export(reel);
        if (!sub.equals(List.of("import")) || !q.method().equals("POST")) return null;
        return service.intoVideo(reel, q.body());
    }

    // ------------------------------------------------------------ a whole new video (New video → Import from JSON)

    /** POST /reels/import; null for any other request. */
    public static Response newVideo(Request q) {
        if (!q.is("POST", "reels", "import")) return null;
        return service.newVideo(q.body());
    }

    /** POST /projects/import: the check (or the import) of one document; null for any other request. */
    public static Response newProject(Request q) {
        if (!q.is("POST", "projects", "import")) return null;
        return service.newProject(q.body());
    }
}
