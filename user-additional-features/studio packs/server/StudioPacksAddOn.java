package pixelstudios.addons.studiopacks;

import pixelstudios.addons.AddOns;
import pixelstudios.addons.studiopacks.dao.StudioPackDao;
import pixelstudios.addons.studiopacks.web.StudioPacksRoutes;
import pixelstudios.http.Request;
import pixelstudios.http.Response;

/**
 * Studio packs (2026-12-24, owner): things the studio's authors made (guides, creation styles, agent instructions…),
 * kept as packs in this add-on's folder {@code user-studio-packs/} that anyone can import into their own cards, and a
 * Create pack tool that writes one from your own cards. The page imports by calling the studio's own card routes, so the
 * saving rules (names, limits) stay in one place; this part only reads and writes the packs' files.
 */
public final class StudioPacksAddOn implements AddOns.Server {
    private final StudioPacksRoutes routes = new StudioPacksRoutes(new StudioPackDao());

    public StudioPacksAddOn() {}

    @Override public Response route(Request q) { return routes.route(q); }
}
