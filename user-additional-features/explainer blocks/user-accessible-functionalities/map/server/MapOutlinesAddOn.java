package pixelstudios.addons.explainerblocks.map;

import pixelstudios.addons.AddOns;
import pixelstudios.addons.explainerblocks.map.service.MapOutlines;
import pixelstudios.addons.explainerblocks.map.web.MapRoutes;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

/**
 * The map block's outlines (2026-12-13, the owner): GeoJSON files the owner puts in user-data/explainer-blocks/maps/ once,
 * by the guide's steps. The add-on lets the page fetch them (.geojson from that folder only) and list them
 * (web/MapRoutes, service/MapOutlines); the map is drawn into the scene as plain SVG, so a render needs no file.
 */
public final class MapOutlinesAddOn implements AddOns.Server {
    public MapOutlinesAddOn() {}

    @Override public Map<String, Path> served() { return Map.of(".geojson", MapOutlines.dir()); }

    @Override public Response route(Request q) throws IOException { return MapRoutes.route(q); }
}
