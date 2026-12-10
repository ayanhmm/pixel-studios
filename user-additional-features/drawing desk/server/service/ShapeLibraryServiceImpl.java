package pixelstudios.addons.drawingdesk.service;

import pixelstudios.addons.drawingdesk.api.DrawingDeskKeys;
import pixelstudios.addons.drawingdesk.api.ShapeLibraryService;
import pixelstudios.addons.drawingdesk.dao.PackDao;
import pixelstudios.http.Resp;
import pixelstudios.util.Keys;
import pixelstudios.util.U;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The ready-made shapes, read from the packs each time they are asked for. */
public final class ShapeLibraryServiceImpl implements ShapeLibraryService {
    private final PackLibrary library;

    public ShapeLibraryServiceImpl(PackDao packs) { this.library = new PackLibrary(packs); }

    @Override public Resp packs() { return Resp.ok(library.read()); }

    /**
     * (found testing: all five indexes together were 20 KB, so a model got only the first part, the animals) without a
     * pack: every pack's categories with their shape names only; with ?pack=: that pack's whole index (layers, colours).
     */
    @Override public Resp index(String pack) throws IOException {
        List<Object> all = library.indexes();
        if (!pack.isBlank()) {
            for (Map<String, Object> p : U.maps(all)) if (PackLibrary.named(p, pack)) return Resp.ok(p);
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

    @Override public Resp shapes(Map<String, String> q) {
        Map<String, Object> all = library.read();
        String pack = q.getOrDefault(DrawingDeskKeys.PACK, ""), cat = q.getOrDefault(Keys.CATEGORY, "");
        List<Object> out = new ArrayList<>(), missing = new ArrayList<>();
        for (String n : q.getOrDefault(Keys.NAMES, "").split("\\|")) {
            if (n.isBlank()) continue;
            Map<String, Object> sh = PackLibrary.find(all, pack, cat, n.strip());
            if (sh == null) missing.add(n.strip()); else out.add(sh);
        }
        if (out.isEmpty()) return Resp.err(404, "No such shapes in " + pack + " → " + cat + (missing.isEmpty() ? "" : ": " + missing) + "." + PackLibrary.choices(all, pack, cat));
        return Resp.ok(U.obj(Keys.SHAPES, out, Keys.MISSING, missing));
    }

    @Override public Resp compose(Map<String, Object> body) throws IOException { return ReadymadeCompose.compose(body, library); }
}
