package pixelstudios;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The drawing desk's server part (2026-12-03): its ready-made shapes, read from this add-on's folder
 * {@code user-readymade-shapes/} each time the desk opens (inside Pixel Studios, or on its own with start.sh).
 * A pack is one file, {@code <pack>.json} (Ayan: one file per pack, easy to hand around): {name, for: [character |
 * scene | object], order?, note?, categories: [{name, viewBox, shapes: [{name, svg, own_view?}]}]}, where each shape's
 * svg is a whole SVG whose groups say which layer they go on ({@code data-desk-layer}; empty = the layer you're on).
 *
 * <p>{@code GET /api/drawing-desk/packs} → {packs: [{file, name, for, order, categories: [{name, viewBox, shapes:
 * [{name, svg, own_view?}]}]}], problems: [text]}: a pack or shape that can't be read is left out and named in problems.
 */
public final class DrawingDeskAddOn implements AddOns.Server {
    public DrawingDeskAddOn() {}

    static final String SHAPES = "user-readymade-shapes";
    static final long MAX_PACK = 20_000_000;
    static final String VIEWBOX = "-?[0-9.]+([ ,]+-?[0-9.]+){3}";   // a viewBox: four numbers

    @Override public Api.Resp route(Api.Req q) {
        if (!q.method().equals("GET") || !q.parts().equals(List.of("drawing-desk", "packs"))) return null;
        Path root = AddOns.folder("drawing-desk").resolve(SHAPES);
        List<Object> packs = new ArrayList<>(), problems = new ArrayList<>();
        List<Path> files = new ArrayList<>();
        if (Files.isDirectory(root))
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(root)) {
                for (Path f : ds) {
                    String n = f.getFileName().toString();
                    if (n.startsWith(".")) continue;
                    if (Files.isDirectory(f)) problems.add("“" + n + "” is a folder: a pack is one .json file");
                    else if (n.toLowerCase().endsWith(".json")) files.add(f);
                }
            } catch (IOException e) { problems.add("The shapes folder can't be read: " + e.getMessage()); }
        files.sort(null);
        for (Path f : files) {
            String file = f.getFileName().toString();
            Map<String, Object> m;
            try {
                if (Files.size(f) > MAX_PACK) throw new IOException("too big");
                m = U.map(Json.parse(Files.readString(f)));
            } catch (IOException | RuntimeException e) { problems.add("“" + file + "” can't be read (a pack is JSON with name, for and categories)"); continue; }
            List<Object> cats = new ArrayList<>();
            for (Map<String, Object> c : U.maps(m.get("categories"))) {
                List<Object> shapes = new ArrayList<>();
                for (Map<String, Object> s : U.maps(c.get("shapes"))) {
                    String svg = U.str(s, "svg").strip();
                    if (!svg.matches("(?is)<svg[\\s>].*</svg>")) { problems.add("“" + file + "” → " + U.str(c, "name") + " → " + U.str(s, "name") + ": its svg isn't an SVG"); continue; }
                    // (code review 2026-12-08 #32) a shared pack is cleaned like any SVG put into the page (no scripts, handlers or outside links)
                    try { svg = Images.cleanSvg(svg); } catch (IllegalArgumentException bad) { problems.add("“" + file + "” → " + U.str(c, "name") + " → " + U.str(s, "name") + ": " + bad.getMessage()); continue; }
                    Map<String, Object> o = U.obj("name", U.str(s, "name"), "svg", svg);
                    if (U.truthy(s, "own_view")) o.put("own_view", true);
                    shapes.add(o);
                }
                String vb = U.str(c, "viewBox").strip();   // only numbers (it's written into the page as an attribute)
                if (!vb.matches(VIEWBOX)) { if (!vb.isEmpty()) problems.add("“" + file + "” → " + U.str(c, "name") + ": its viewBox is four numbers"); vb = ""; }
                cats.add(U.obj("name", U.str(c, "name"), "viewBox", vb, "shapes", shapes));
            }
            packs.add(U.obj("file", file, "name", U.truthy(m, "name") ? U.str(m, "name") : file.replaceFirst("(?i)\\.json$", ""), "for", U.list(m.get("for")),
                    "order", m.get("order") instanceof Number n ? n : 50L, "categories", cats));
        }
        return Api.Resp.ok(U.obj("packs", packs, "problems", problems));
    }
}
