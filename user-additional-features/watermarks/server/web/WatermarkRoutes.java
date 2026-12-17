package pixelstudios.addons.watermarks.web;

import pixelstudios.addons.watermarks.api.WatermarkFolderService;
import pixelstudios.addons.watermarks.api.WatermarkService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/** /api/watermarks. */
public final class WatermarkRoutes {
    private final WatermarkService marks;
    private final WatermarkFolderService folders;

    public WatermarkRoutes(WatermarkService marks, WatermarkFolderService folders) {
        this.marks = marks;
        this.folders = folders;
    }

    public Response route(Request q) throws IOException {
        if (q.parts().isEmpty() || !q.parts().get(0).equals("watermarks")) return null;
        synchronized (Store.LOCK) { return locked(q); }
    }

    /** GET is in /state (`watermarks`, `watermark_folders`, `watermark_fonts`).
     *  POST /watermarks {id?, name, kind: picture|text, text?, color?, font?, style?, folder?, place?, places?};
     *  POST /watermarks/&lt;id&gt;/image (raw picture, header X-Filename); DELETE /watermarks/&lt;id&gt;;
     *  POST /watermarks/folders {name, from?} adds a folder (or renames `from`); DELETE /watermarks/folders/&lt;name&gt;. */
    private Response locked(Request q) throws IOException {
        List<String> parts = q.parts();
        Map<String, Object> body = q.body();
        if (parts.size() >= 2 && parts.get(1).equals("folders")) return folderRoute(q, parts, body);
        if (q.is("POST", "watermarks")) return marks.save(body);
        if (parts.size() < 2) return null;
        Map<String, Object> w = Store.WATERMARKS.get(parts.get(1));
        if (w == null) return Response.err(404, "No such watermark.");
        if (q.method().equals("POST") && parts.size() == 3 && parts.get(2).equals("image")) return marks.setPicture(w, q.upload(), q.filename());
        if (q.method().equals("POST") && parts.size() == 3 && parts.get(2).equals("await")) return marks.await(w, body);   // made on an image site: the next picture from it
        if (q.method().equals("POST") && parts.size() == 3 && parts.get(2).equals("cancel")) return marks.cancel(w);
        if (q.method().equals("DELETE") && parts.size() == 2) return marks.delete(w);
        return null;
    }

    private Response folderRoute(Request q, List<String> parts, Map<String, Object> body) {
        if (q.method().equals("POST") && parts.size() == 2) return folders.save(body);
        if (q.method().equals("DELETE") && parts.size() == 3) return folders.delete(parts.get(2));
        return null;
    }
}
