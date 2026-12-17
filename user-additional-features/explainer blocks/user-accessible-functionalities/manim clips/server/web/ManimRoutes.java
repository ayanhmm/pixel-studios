package pixelstudios.addons.explainerblocks.manim.web;

import pixelstudios.addons.explainerblocks.manim.service.ManimClips;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.io.IOException;

/** The Manim clips block's routes: GET /api/explainer-blocks/manim (can a clip be made here?) and
 *  POST /api/explainer-blocks/manim/render {recipe, params, shape} (make one into Catalog → Videos). */
public final class ManimRoutes {
    private ManimRoutes() {}

    public static Response route(Request q) throws IOException {
        if (q.is("GET", "explainer-blocks", "manim")) return Response.ok(ManimClips.status(false));
        if (q.is("POST", "explainer-blocks", "manim", "render")) return ManimClips.render(q.body());
        return null;
    }
}
