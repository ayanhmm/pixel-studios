package pixelstudios.addons.drawingdesk;

import pixelstudios.addons.drawingdesk.dao.PackDao;
import pixelstudios.addons.drawingdesk.service.ShapeLibraryServiceImpl;
import pixelstudios.addons.drawingdesk.web.DrawingDeskRoutes;
import pixelstudios.addons.AddOns;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;

/**
 * The drawing desk's server part (2026-12-03): its ready-made shapes, read from this add-on's folder
 * {@code user-readymade-shapes/} each time the desk opens (inside Pixel Studios, or on its own with start.sh).
 * A pack is one file, {@code <pack>.json} (owner: one file per pack, easy to hand around): {name, for: [character |
 * scene | object], order?, note?, categories: [{name, viewBox, shapes: [{name, svg, own_view?}]}]}, where each shape's
 * svg is a whole SVG whose groups say which layer they go on ({@code data-desk-layer}; empty = the layer you're on).
 *
 * <p>{@code GET /api/drawing-desk/packs} → {packs: [{file, name, for, order, categories: [{name, viewBox, shapes:
 * [{name, svg, own_view?}]}]}], problems: [text]}: a pack or shape that can't be read is left out and named in problems.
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
 */
public final class DrawingDeskAddOn implements AddOns.Server {
    private final DrawingDeskRoutes routes = new DrawingDeskRoutes(new ShapeLibraryServiceImpl(new PackDao()));

    public DrawingDeskAddOn() {}

    @Override public Resp route(Req q) { return routes.route(q); }
}
