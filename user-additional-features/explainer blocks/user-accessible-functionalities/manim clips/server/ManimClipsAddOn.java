package pixelstudios.addons.explainerblocks.manim;

import pixelstudios.addons.AddOns;
import pixelstudios.addons.explainerblocks.manim.web.ManimRoutes;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.io.IOException;

/**
 * The Manim clips block's maker (2026-12-13, the owner): a short maths or diagram clip made by Manim Community Edition on
 * this Mac from one of the recipes in host/pixel_manim.py and its numbers, then kept in Catalog → Videos (tagged manim)
 * for the block to play. Manim and its Python are the owner's, set up once by the guide's steps in
 * user-data/explainer-blocks/manim/.venv (and BasicTeX for equations); the studio installs and downloads nothing.
 * Routes in web/ManimRoutes, the making in service/ManimClips (one clip at a time, each stopped after 5 minutes).
 */
public final class ManimClipsAddOn implements AddOns.Server {
    public ManimClipsAddOn() {}

    @Override public Response route(Request q) throws IOException { return ManimRoutes.route(q); }
}
