package pixelstudios.addons.drawingdesk.web;

import pixelstudios.addons.drawingdesk.api.DrawingDeskKeys;
import pixelstudios.addons.drawingdesk.api.ShapeLibraryService;
import pixelstudios.addons.drawingdesk.dao.PackDao;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.List;

/** The drawing desk's routes, all under drawing-desk. */
public final class DrawingDeskRoutes {
    private final ShapeLibraryService shapes;

    private final PackDao dao;

    public DrawingDeskRoutes(ShapeLibraryService shapes) { this(shapes, null); }

    /** (2026-12-24) dao: where a shapes pack brought in from Studio packs is kept. */
    public DrawingDeskRoutes(ShapeLibraryService shapes, PackDao dao) { this.shapes = shapes; this.dao = dao; }

    public Response route(Request q) {
        if (q.parts().size() < 2 || !q.parts().get(0).equals("drawing-desk")) return null;
        try {
            if (q.method().equals("GET") && q.parts().equals(List.of("drawing-desk", "packs", "index"))) return shapes.index(q.query().getOrDefault(DrawingDeskKeys.PACK, ""));
            if (q.method().equals("GET") && q.parts().equals(List.of("drawing-desk", "shapes"))) return shapes.shapes(q.query());
            if (q.method().equals("POST") && q.parts().equals(List.of("drawing-desk", "compose"))) return shapes.compose(q.body());
            // POST packs/import {pack: {name, for, categories: [{name, viewBox, shapes}]}}: a whole pack, kept as one file of your own (Studio packs imports with it)
            if (q.method().equals("POST") && dao != null && q.parts().equals(List.of("drawing-desk", "packs", "import")))
                return Response.ok(Util.obj("file", dao.saveImported(Util.map(q.body().get("pack")))));
        } catch (IOException e) { return Response.err(500, e.getMessage()); }
        if (!q.method().equals("GET") || !q.parts().equals(List.of("drawing-desk", "packs"))) return null;
        return shapes.packs();
    }
}
