package pixelstudios.addons.drawingdesk.web;

import pixelstudios.addons.drawingdesk.api.DrawingDeskKeys;
import pixelstudios.addons.drawingdesk.api.ShapeLibraryService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.io.IOException;
import java.util.List;

/** The drawing desk's routes, all under drawing-desk. */
public final class DrawingDeskRoutes {
    private final ShapeLibraryService shapes;

    public DrawingDeskRoutes(ShapeLibraryService shapes) { this.shapes = shapes; }

    public Response route(Request q) {
        if (q.parts().size() < 2 || !q.parts().get(0).equals("drawing-desk")) return null;
        try {
            if (q.method().equals("GET") && q.parts().equals(List.of("drawing-desk", "packs", "index"))) return shapes.index(q.query().getOrDefault(DrawingDeskKeys.PACK, ""));
            if (q.method().equals("GET") && q.parts().equals(List.of("drawing-desk", "shapes"))) return shapes.shapes(q.query());
            if (q.method().equals("POST") && q.parts().equals(List.of("drawing-desk", "compose"))) return shapes.compose(q.body());
        } catch (IOException e) { return Response.err(500, e.getMessage()); }
        if (!q.method().equals("GET") || !q.parts().equals(List.of("drawing-desk", "packs"))) return null;
        return shapes.packs();
    }
}
