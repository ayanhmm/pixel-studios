package pixelstudios.addons.drawingdesk;

import pixelstudios.util.Keys;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.addons.AddOns;
import pixelstudios.catalog.Images;
import pixelstudios.util.Json;
import pixelstudios.util.U;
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
 *
 * <p>(2026-12-09, Ayan: "allow the models to access the user-readymade items from the drawing desk so that it can create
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
    public DrawingDeskAddOn() {}

    static final String SHAPES = "user-readymade-shapes";
    static final long MAX_PACK = 20_000_000;
    static final String VIEWBOX = "-?[0-9.]+([ ,]+-?[0-9.]+){3}";   // a viewBox: four numbers

    @Override public Resp route(Req q) {
        if (q.parts().size() < 2 || !q.parts().get(0).equals("drawing-desk")) return null;
        try {
            if (q.method().equals("GET") && q.parts().equals(List.of("drawing-desk", "packs", "index"))) return index(q.query().getOrDefault(DrawingDeskKeys.PACK, ""));
            if (q.method().equals("GET") && q.parts().equals(List.of("drawing-desk", "shapes"))) return shapes(q.query());
            if (q.method().equals("POST") && q.parts().equals(List.of("drawing-desk", "compose"))) return ReadymadeCompose.compose(q.body());
        } catch (IOException e) { return Resp.err(500, e.getMessage()); }
        if (!q.method().equals("GET") || !q.parts().equals(List.of("drawing-desk", "packs"))) return null;
        return Resp.ok(readPacks());
    }

    /** Every pack as GET packs gives it ({packs, problems}); a file ending .index.json is a pack's index, not a pack. */
    static Map<String, Object> readPacks() {
        Path root = AddOns.folder("drawing-desk").resolve(SHAPES);
        List<Object> packs = new ArrayList<>(), problems = new ArrayList<>();
        List<Path> files = new ArrayList<>();
        if (Files.isDirectory(root))
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(root)) {
                for (Path f : ds) {
                    String n = f.getFileName().toString();
                    if (n.startsWith(".")) continue;
                    if (Files.isDirectory(f)) problems.add("“" + n + "” is a folder: a pack is one .json file");
                    else if (n.toLowerCase().endsWith(".json") && !n.toLowerCase().endsWith(".index.json")) files.add(f);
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
            for (Map<String, Object> c : U.maps(m.get(Keys.CATEGORIES))) {
                List<Object> shapes = new ArrayList<>();
                for (Map<String, Object> s : U.maps(c.get(Keys.SHAPES))) {
                    String svg = U.str(s, Keys.SVG).strip();
                    if (!svg.matches("(?is)<svg[\\s>].*</svg>")) { problems.add("“" + file + "” → " + U.str(c, Keys.NAME) + " → " + U.str(s, Keys.NAME) + ": its svg isn't an SVG"); continue; }
                    // (code review 2026-12-08 #32) a shared pack is cleaned like any SVG put into the page (no scripts, handlers or outside links)
                    try { svg = Images.cleanSvg(svg); } catch (IllegalArgumentException bad) { problems.add("“" + file + "” → " + U.str(c, Keys.NAME) + " → " + U.str(s, Keys.NAME) + ": " + bad.getMessage()); continue; }
                    Map<String, Object> o = U.obj(Keys.NAME, U.str(s, Keys.NAME), Keys.SVG, svg);
                    if (U.truthy(s, DrawingDeskKeys.OWN_VIEW)) o.put(DrawingDeskKeys.OWN_VIEW, true);
                    shapes.add(o);
                }
                String vb = U.str(c, DrawingDeskKeys.VIEW_BOX).strip();   // only numbers (it's written into the page as an attribute)
                if (!vb.matches(VIEWBOX)) { if (!vb.isEmpty()) problems.add("“" + file + "” → " + U.str(c, Keys.NAME) + ": its viewBox is four numbers"); vb = ""; }
                cats.add(U.obj(Keys.NAME, U.str(c, Keys.NAME), DrawingDeskKeys.VIEW_BOX, vb, Keys.SHAPES, shapes));
            }
            packs.add(U.obj(Keys.FILE, file, Keys.NAME, U.truthy(m, Keys.NAME) ? U.str(m, Keys.NAME) : file.replaceFirst("(?i)\\.json$", ""), DrawingDeskKeys.FOR, U.list(m.get(DrawingDeskKeys.FOR)),
                    Keys.ORDER, m.get(Keys.ORDER) instanceof Number n ? n : 50L, Keys.CATEGORIES, cats));
        }
        return U.obj(DrawingDeskKeys.PACKS, packs, DrawingDeskKeys.PROBLEMS, problems);
    }

    // ------------------------------------------------------------ indexes (2026-12-09)
    private static final java.util.regex.Pattern LAYER = java.util.regex.Pattern.compile("data-desk-layer=\"([^\"]*)\"");
    private static final java.util.regex.Pattern COLOUR = java.util.regex.Pattern.compile("(?:fill|stroke)=\"(#[0-9a-fA-F]{3,6})\"");

    /**
     * (found testing: all five indexes together were 20 KB, so a model got only the first part, the animals) without a
     * pack: every pack's categories with their shape names only; with ?pack=: that pack's whole index (layers, colours).
     */
    static Resp index(String pack) throws IOException {
        List<Object> all = indexes();
        if (!pack.isBlank()) {
            for (Map<String, Object> p : U.maps(all)) if (named(p, pack)) return Resp.ok(p);
            return Resp.err(404, "No pack " + pack + ". The packs: " + U.maps(all).stream().map(p -> U.str(p, Keys.FILE).replaceFirst("\\.json$", "")).toList() + ".");
        }
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> p : U.maps(all)) {
            List<Object> cats = new ArrayList<>();
            for (Map<String, Object> c : U.maps(p.get(Keys.CATEGORIES))) cats.add(U.obj(Keys.NAME, U.str(c, Keys.NAME), Keys.SHAPES, U.maps(c.get(Keys.SHAPES)).stream().map(x -> U.str(x, Keys.NAME)).toList()));
            out.add(U.obj(DrawingDeskKeys.PACK, U.str(p, Keys.FILE).replaceFirst("\\.json$", ""), Keys.NAME, U.str(p, Keys.NAME), DrawingDeskKeys.FOR, p.get(DrawingDeskKeys.FOR), Keys.CATEGORIES, cats));
        }
        return Resp.ok(U.obj(DrawingDeskKeys.PACKS, out, Keys.MORE, "Ask with ?pack=<pack> for each shape's layers and colours."));
    }

    static boolean named(Map<String, Object> p, String pack) {
        return U.str(p, Keys.FILE).equalsIgnoreCase(pack) || U.str(p, Keys.NAME).equalsIgnoreCase(pack) || U.str(p, Keys.FILE).equalsIgnoreCase(pack + ".json");
    }

    /** What a wrong name gets: the names that are there, in that pack's category (or the categories, or the packs). */
    static String choices(Map<String, Object> packs, String pack, String category) {
        for (Map<String, Object> p : U.maps(packs.get(DrawingDeskKeys.PACKS))) if (named(p, pack)) {
            for (Map<String, Object> c : U.maps(p.get(Keys.CATEGORIES))) if (U.str(c, Keys.NAME).equalsIgnoreCase(category))
                return " In " + pack + " → " + U.str(c, Keys.NAME) + " there are: " + String.join(", ", U.maps(c.get(Keys.SHAPES)).stream().map(x -> U.str(x, Keys.NAME)).toList()) + ".";
            return " " + pack + " has the categories: " + String.join(", ", U.maps(p.get(Keys.CATEGORIES)).stream().map(c -> U.str(c, Keys.NAME)).toList()) + ".";
        }
        return " The packs: " + String.join(", ", U.maps(packs.get(DrawingDeskKeys.PACKS)).stream().map(p -> U.str(p, Keys.FILE).replaceFirst("\\.json$", "")).toList()) + ".";
    }

    /** Each pack's index, from its .index.json when that is newer than the pack, else made now and written. */
    static List<Object> indexes() throws IOException {
        Path root = AddOns.folder("drawing-desk").resolve(SHAPES);
        List<Object> out = new ArrayList<>();
        Map<String, Object> all = null;
        for (Path f : packFiles(root)) {
            String file = f.getFileName().toString();
            Path ix = root.resolve(file.replaceFirst("(?i)\\.json$", "") + ".index.json");
            if (Files.isRegularFile(ix) && Files.getLastModifiedTime(ix).compareTo(Files.getLastModifiedTime(f)) >= 0) {
                try { out.add(Json.parse(Files.readString(ix))); continue; } catch (RuntimeException bad) { /* made again below */ }
            }
            if (all == null) all = readPacks();
            for (Map<String, Object> p : U.maps(all.get(DrawingDeskKeys.PACKS))) if (U.str(p, Keys.FILE).equals(file)) {
                Map<String, Object> idx = index(p);
                out.add(idx);
                try { Files.writeString(ix, Json.write(idx)); } catch (IOException e) { /* a read-only folder: the index is still answered */ }
            }
        }
        return out;
    }

    static List<Path> packFiles(Path root) throws IOException {
        List<Path> files = new ArrayList<>();
        if (!Files.isDirectory(root)) return files;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(root)) {
            for (Path f : ds) { String n = f.getFileName().toString().toLowerCase(); if (!n.startsWith(".") && Files.isRegularFile(f) && n.endsWith(".json") && !n.endsWith(".index.json")) files.add(f); }
        }
        files.sort(null);
        return files;
    }

    static Map<String, Object> index(Map<String, Object> p) {
        List<Object> cats = new ArrayList<>();
        for (Map<String, Object> c : U.maps(p.get(Keys.CATEGORIES))) {
            List<Object> shapes = new ArrayList<>();
            for (Map<String, Object> sh : U.maps(c.get(Keys.SHAPES))) {
                String svg = U.str(sh, Keys.SVG);
                java.util.LinkedHashSet<String> layers = new java.util.LinkedHashSet<>(), colours = new java.util.LinkedHashSet<>();
                for (var m = LAYER.matcher(svg); m.find(); ) layers.add(m.group(1).isEmpty() ? "(the layer you're on)" : m.group(1));
                for (var m = COLOUR.matcher(svg); m.find() && colours.size() < 8; ) colours.add(m.group(1).toLowerCase());
                shapes.add(U.obj(Keys.NAME, U.str(sh, Keys.NAME), Keys.LAYERS, new ArrayList<>(layers), DrawingDeskKeys.COLORS, new ArrayList<>(colours)));
            }
            cats.add(U.obj(Keys.NAME, U.str(c, Keys.NAME), DrawingDeskKeys.VIEW_BOX, U.str(c, DrawingDeskKeys.VIEW_BOX), Keys.SHAPES, shapes));
        }
        return U.obj(Keys.FILE, U.str(p, Keys.FILE), Keys.NAME, U.str(p, Keys.NAME), DrawingDeskKeys.FOR, p.get(DrawingDeskKeys.FOR), Keys.CATEGORIES, cats);
    }

    // ------------------------------------------------------------ shapes and composing (2026-12-09)
    static Map<String, Object> find(Map<String, Object> packs, String pack, String category, String shape) {
        for (Map<String, Object> p : U.maps(packs.get(DrawingDeskKeys.PACKS))) {
            if (!named(p, pack)) continue;
            for (Map<String, Object> c : U.maps(p.get(Keys.CATEGORIES))) if (U.str(c, Keys.NAME).equalsIgnoreCase(category))
                for (Map<String, Object> sh : U.maps(c.get(Keys.SHAPES))) if (U.str(sh, Keys.NAME).equalsIgnoreCase(shape))
                    return U.obj(Keys.NAME, U.str(sh, Keys.NAME), Keys.CATEGORY, U.str(c, Keys.NAME), DrawingDeskKeys.VIEW_BOX, U.str(c, DrawingDeskKeys.VIEW_BOX), Keys.SVG, U.str(sh, Keys.SVG));
        }
        return null;
    }

    static Resp shapes(Map<String, String> q) {
        Map<String, Object> all = readPacks();
        String pack = q.getOrDefault(DrawingDeskKeys.PACK, ""), cat = q.getOrDefault(Keys.CATEGORY, "");
        List<Object> out = new ArrayList<>(), missing = new ArrayList<>();
        for (String n : q.getOrDefault(Keys.NAMES, "").split("\\|")) {
            if (n.isBlank()) continue;
            Map<String, Object> sh = find(all, pack, cat, n.strip());
            if (sh == null) missing.add(n.strip()); else out.add(sh);
        }
        if (out.isEmpty()) return Resp.err(404, "No such shapes in " + pack + " → " + cat + (missing.isEmpty() ? "" : ": " + missing) + "." + choices(all, pack, cat));
        return Resp.ok(U.obj(Keys.SHAPES, out, Keys.MISSING, missing));
    }

    /** The top-level groups of an SVG that say their layer: [[layer, inner markup]] (nested groups kept whole). */
    static List<String[]> layersOf(String svg) {
        List<String[]> out = new ArrayList<>();
        int i = 0;
        while (true) {
            int at = svg.indexOf("data-desk-layer=\"", i);
            if (at < 0) break;
            int open = svg.lastIndexOf("<g", at), endTag = svg.indexOf('>', at);
            String layer = svg.substring(at + 17, svg.indexOf('"', at + 17));
            int depth = 1, k = endTag + 1;
            while (depth > 0 && k < svg.length()) {
                int o = svg.indexOf("<g", k), c = svg.indexOf("</g>", k);
                if (c < 0) break;
                if (o >= 0 && o < c && (svg.charAt(o + 2) == ' ' || svg.charAt(o + 2) == '>')) { depth++; k = o + 2; } else { depth--; k = c + 4; }
            }
            if (open < 0 || depth != 0) break;
            out.add(new String[] { layer, svg.substring(endTag + 1, k - 4) });
            i = k;
        }
        return out;
    }



}
