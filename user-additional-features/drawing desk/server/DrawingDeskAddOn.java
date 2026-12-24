package pixelstudios.addons.drawingdesk;

import pixelstudios.util.Log;
import pixelstudios.addons.drawingdesk.dao.PackDao;
import pixelstudios.addons.drawingdesk.service.ShapeLibraryServiceImpl;
import pixelstudios.addons.drawingdesk.web.DrawingDeskRoutes;
import pixelstudios.addons.AddOns;
import pixelstudios.addons.IndexSource;
import pixelstudios.addons.drawingdesk.api.DrawingDeskKeys;
import pixelstudios.addons.drawingdesk.api.ShapeLibraryService;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The drawing desk's server part (2026-12-03): its ready-made shapes, read from this add-on's folder
 * {@code user-readymade-shapes/} each time the desk opens (inside Pixel Studios, or on its own with start.sh).
 * A pack is a folder, {@code <pack>/} (2026-12-16, owner: one JSON per object, so a search result is fetched alone):
 * {@code pack.json} {name, for: [character | scene | object], order?, note?, categories: [{name, viewBox, folder}]} and in
 * each category's folder one {@code <shape>.json} {name, description, order, svg, own_view?}. A pack can still be one file,
 * {@code <pack>.json} (easy to hand around): {name, for, order?, note?, categories: [{name, viewBox, shapes: [{name,
 * description?, svg, own_view?}]}]}. Each shape's svg is a whole SVG whose groups say which layer they go on
 * ({@code data-desk-layer}; empty = the layer you're on).
 *
 * <p>{@code GET /api/drawing-desk/packs} → {packs: [{file, folder?, name, for, order, categories: [{name, viewBox, shapes:
 * [{name, description?, svg, own_view?}]}]}], problems: [text]} ({@code file} is {@code <pack>.json} for a folder too): a pack or shape that can't be read is left out and named in problems.
 *
 * <p>(2026-12-09, owner: "allow the models to access the user-readymade items from the drawing desk so that it can create
 * better characters, you may add index files with each pack so that this process becomes faster")
 * <ul>
 * <li>{@code GET /api/drawing-desk/packs/index} → {packs: [index]}: each pack's index, a short list of its shapes (no SVG):
 *     per category its viewBox, per shape its layers ({@code data-desk-layer}) and colours. Kept beside the pack as
 *     {@code <pack>.index.json}, written again whenever the pack is newer (so a hand-added pack gets one too); files
 *     ending {@code .index.json} are not packs.</li>
 * <li>{@code GET /api/drawing-desk/shapes?pack=…&category=…&names=a|b} → {shapes: [{name, category, viewBox, layers, svg}]}.</li>
 * <li>{@code POST /api/drawing-desk/compose} {kind: character | scene | object, name, pieces: [{pack, category, shape,
 *     colors?: {"#old": "#new"}, move?: {x, y, scale}}], jointed?, tags?, save? (default true), image_id? (put together again over that drawing)} → the pieces put together in the desk's
 *     layer order. A character is built on the house rig (200 x 400) as the desk saves one: ps-head (with face, eyes, the
 *     two mouths and expression layers inside it), ps-arm-l/r with what each hand holds, ps-leg-l/r, each turning at its
 *     joint; jointed splits each arm at the elbow (ps-forearm-*) and each leg at the knee (ps-shin-*). Saved (unless save is false), it's
 *     added to Catalog → Images (as POST images/code) and the picture comes back; else {svg}.</li>
 * </ul>
 *
 * <p>(2026-12-16, owner) Its shapes are a source the studio can search and index ({@link AddOns.Indexable}): "readymades",
 * each read as its name, description, category and pack. A result is fetched with GET shapes.
 */
public final class DrawingDeskAddOn implements AddOns.Server, AddOns.Indexable {
    private final PackDao packDao = new PackDao();
    private final ShapeLibraryService shapes = new ShapeLibraryServiceImpl(packDao);
    private final DrawingDeskRoutes routes = new DrawingDeskRoutes(shapes, packDao);

    public DrawingDeskAddOn() {}

    @Override public Response route(Request q) { return routes.route(q); }

    @Override public List<IndexSource> indexSources() {
        List<IndexSource.Field> fields = List.of(new IndexSource.Field(Keys.NAME, "Name", ""), new IndexSource.Field(Keys.DESCRIPTION, "Description", ""),
                new IndexSource.Field(Keys.CATEGORY, "Category", "In: "), new IndexSource.Field(DrawingDeskKeys.PACK, "Pack", "Pack: "));
        return List.of(new IndexSource("readymades", "Drawing desk ready-made shapes", "pieces to build characters, scenes and objects on the drawing desk; "
                + "GET /api/drawing-desk/shapes?pack=&category=&names= gives one's SVG, POST /api/drawing-desk/compose puts pieces together", fields, this::items));
    }

    private List<IndexSource.Item> items() {
        List<IndexSource.Item> out = new ArrayList<>();
        try {
            for (Map<String, Object> s : shapes.shapeList()) {
                String pack = Util.str(s, DrawingDeskKeys.PACK), cat = Util.str(s, Keys.CATEGORY), name = Util.str(s, Keys.NAME);
                List<String> tags = new ArrayList<>();
                for (Object f : Util.list(s.get(DrawingDeskKeys.FOR))) tags.add(String.valueOf(f));
                String get = "/api/drawing-desk/shapes?pack=" + enc(pack) + "&category=" + enc(cat) + "&names=" + enc(name);
                out.add(new IndexSource.Item(pack + "/" + cat + "/" + name, "ready-made shape", name,
                        Map.of(Keys.NAME, name, Keys.DESCRIPTION, Util.str(s, Keys.DESCRIPTION), Keys.CATEGORY, cat, DrawingDeskKeys.PACK, Util.str(s, DrawingDeskKeys.PACK_NAME)),
                        tags, Map.of("get", get, DrawingDeskKeys.PACK, pack, Keys.CATEGORY, cat, Keys.NAME, name)));
            }
        } catch (java.io.IOException e) { Log.warn("Drawing desk: its shapes can't be listed for search: " + e.getMessage()); }
        return out;
    }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20"); }
}
