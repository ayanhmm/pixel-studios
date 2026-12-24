package pixelstudios.addons.drawingdesk.service;

import pixelstudios.addons.drawingdesk.api.DrawingDeskKeys;
import pixelstudios.addons.drawingdesk.api.ShapeLibraryService;
import pixelstudios.addons.drawingdesk.dao.PackDao;
import pixelstudios.http.Response;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The ready-made shapes, read from the packs each time they are asked for. */
public final class ShapeLibraryServiceImpl implements ShapeLibraryService {
    private final PackLibrary library;

    public ShapeLibraryServiceImpl(PackDao packs) { this.library = new PackLibrary(packs); }

    @Override public Response packs() { return Response.ok(library.read()); }

    /**
     * (found testing: all five indexes together were 20 KB, so a model got only the first part, the animals) without a
     * pack: every pack's categories with their shape names only; with ?pack=: that pack's whole index (layers, colours).
     */
    @Override public Response index(String pack) throws IOException {
        List<Object> all = library.indexes();
        if (!pack.isBlank()) {
            for (Map<String, Object> p : Util.maps(all)) if (PackLibrary.named(p, pack)) return Response.ok(p);
            return Response.err(404, "No pack " + pack + ". The packs: " + Util.maps(all).stream().map(p -> Util.str(p, Keys.FILE).replaceFirst("\\.json$", "")).toList() + ".");
        }
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> p : Util.maps(all)) {
            List<Object> cats = new ArrayList<>();
            for (Map<String, Object> c : Util.maps(p.get(Keys.CATEGORIES))) cats.add(Util.obj(Keys.NAME, Util.str(c, Keys.NAME), Keys.SHAPES, Util.maps(c.get(Keys.SHAPES)).stream().map(x -> Util.str(x, Keys.NAME)).toList()));
            out.add(Util.obj(DrawingDeskKeys.PACK, Util.str(p, Keys.FILE).replaceFirst("\\.json$", ""), Keys.NAME, Util.str(p, Keys.NAME), DrawingDeskKeys.FOR, p.get(DrawingDeskKeys.FOR), Keys.CATEGORIES, cats));
        }
        return Response.ok(Util.obj(DrawingDeskKeys.PACKS, out, Keys.MORE, "Ask with ?pack=<pack> for each shape's layers and colours."));
    }

    @Override public Response shapes(Map<String, String> q) throws IOException {
        String pack = q.getOrDefault(DrawingDeskKeys.PACK, ""), cat = q.getOrDefault(Keys.CATEGORY, "");
        Map<String, Object> all = library.readOne(pack, cat);   // (2026-12-16) a pack kept as a folder: only that category's files
        List<Object> out = new ArrayList<>(), missing = new ArrayList<>();
        for (String n : q.getOrDefault(Keys.NAMES, "").split("\\|")) {
            if (n.isBlank()) continue;
            Map<String, Object> sh = PackLibrary.find(all, pack, cat, n.strip());
            if (sh == null) missing.add(n.strip()); else out.add(sh);
        }
        if (out.isEmpty()) return Response.err(404, "No such shapes in " + pack + " → " + cat + (missing.isEmpty() ? "" : ": " + missing) + "." + library.elsewhere(missing) + PackLibrary.choices(all, pack, cat));
        return Response.ok(Util.obj(Keys.SHAPES, out, Keys.MISSING, missing));
    }

    @Override public List<Map<String, Object>> shapeList() throws IOException {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> p : Util.maps(library.indexes())) {
            String pack = Util.str(p, Keys.FILE).replaceFirst("\\.json$", "");
            for (Map<String, Object> c : Util.maps(p.get(Keys.CATEGORIES)))
                for (Map<String, Object> sh : Util.maps(c.get(Keys.SHAPES))) {
                    Map<String, Object> o = Util.obj(DrawingDeskKeys.PACK, pack, DrawingDeskKeys.PACK_NAME, Util.str(p, Keys.NAME), DrawingDeskKeys.FOR, Util.list(p.get(DrawingDeskKeys.FOR)),
                            Keys.CATEGORY, Util.str(c, Keys.NAME), Keys.NAME, Util.str(sh, Keys.NAME));
                    if (!Util.str(sh, Keys.DESCRIPTION).isBlank()) o.put(Keys.DESCRIPTION, Util.str(sh, Keys.DESCRIPTION));
                    out.add(o);
                }
        }
        return out;
    }

    @Override public Response compose(Map<String, Object> body) throws IOException { return ReadymadeCompose.compose(body, library); }
}
