package pixelstudios.addons.drawingdesk.service;

import pixelstudios.addons.drawingdesk.api.DrawingDeskKeys;
import pixelstudios.addons.drawingdesk.dao.PackDao;
import pixelstudios.catalog.Images;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The packs as the desk uses them: read and cleaned, their indexes, and a shape found by name. */
final class PackLibrary {
    private static final String VIEWBOX = "-?[0-9.]+([ ,]+-?[0-9.]+){3}";   // a viewBox: four numbers

    private final PackDao dao;

    PackLibrary(PackDao dao) { this.dao = dao; }

    /** Every pack as GET packs gives it ({packs, problems}); a file ending .index.json is a pack's index, not a pack. */
    Map<String, Object> read() {
        List<Object> packs = new ArrayList<>(), problems = new ArrayList<>();
        for (Path f : dao.listing(problems)) {
            Map<String, Object> p = readPack(f, null, problems);
            if (p != null) packs.add(p);
        }
        return Util.obj(DrawingDeskKeys.PACKS, packs, DrawingDeskKeys.PROBLEMS, problems);
    }

    /** One pack, by its name (as named() takes it), with only that category's shapes read when it is a folder
     *  (2026-12-16: a search result fetched by name reads one folder, not every pack): {packs: [it], problems}. */
    Map<String, Object> readOne(String pack, String category) {
        List<Object> problems = new ArrayList<>(), packs = new ArrayList<>();
        for (Path f : dao.listing(problems)) {
            String file = PackDao.fileName(f);
            if (!named(Util.obj(Keys.FILE, file, Keys.NAME, ""), pack)) continue;
            Map<String, Object> p = readPack(f, category, problems);
            if (p != null) packs.add(p);
        }
        if (packs.isEmpty()) return read();   // by its inside name, or not there: every pack (the answer names them)
        return Util.obj(DrawingDeskKeys.PACKS, packs, DrawingDeskKeys.PROBLEMS, problems);
    }

    private Map<String, Object> readPack(Path f, String only, List<Object> problems) {
        String file = PackDao.fileName(f);
        Map<String, Object> m;
        try {
            m = only == null ? dao.read(f, problems) : dao.readCategory(f, only, problems);
        } catch (IOException | RuntimeException e) { problems.add("“" + file + "” can't be read (a pack is JSON with name, for and categories" + (Files.isDirectory(f) ? ", in its pack.json" : "") + ")"); return null; }
        List<Object> cats = new ArrayList<>();
        for (Map<String, Object> c : Util.maps(m.get(Keys.CATEGORIES))) {
            List<Object> shapes = new ArrayList<>();
            for (Map<String, Object> s : Util.maps(c.get(Keys.SHAPES))) {
                String svg = Util.str(s, Keys.SVG).strip();
                if (!svg.matches("(?is)<svg[\\s>].*</svg>")) { problems.add("“" + file + "” → " + Util.str(c, Keys.NAME) + " → " + Util.str(s, Keys.NAME) + ": its svg isn't an SVG"); continue; }
                // (code review 2026-12-08 #32) a shared pack is cleaned like any SVG put into the page (no scripts, handlers or outside links)
                try { svg = Images.cleanSvg(svg); } catch (IllegalArgumentException bad) { problems.add("“" + file + "” → " + Util.str(c, Keys.NAME) + " → " + Util.str(s, Keys.NAME) + ": " + bad.getMessage()); continue; }
                Map<String, Object> o = Util.obj(Keys.NAME, Util.str(s, Keys.NAME), Keys.SVG, svg);
                if (!Util.str(s, Keys.DESCRIPTION).isBlank()) o.put(Keys.DESCRIPTION, Util.cut(Util.str(s, Keys.DESCRIPTION).strip(), 500));   // (2026-12-16) what it is, for search
                if (Util.truthy(s, DrawingDeskKeys.OWN_VIEW)) o.put(DrawingDeskKeys.OWN_VIEW, true);
                shapes.add(o);
            }
            String vb = Util.str(c, DrawingDeskKeys.VIEW_BOX).strip();   // only numbers (it's written into the page as an attribute)
            if (!vb.matches(VIEWBOX)) { if (!vb.isEmpty()) problems.add("“" + file + "” → " + Util.str(c, Keys.NAME) + ": its viewBox is four numbers"); vb = ""; }
            cats.add(Util.obj(Keys.NAME, Util.str(c, Keys.NAME), DrawingDeskKeys.VIEW_BOX, vb, Keys.SHAPES, shapes));
        }
        Map<String, Object> out = Util.obj(Keys.FILE, file, Keys.NAME, Util.truthy(m, Keys.NAME) ? Util.str(m, Keys.NAME) : file.replaceFirst("(?i)\\.json$", ""), DrawingDeskKeys.FOR, Util.list(m.get(DrawingDeskKeys.FOR)),
                Keys.ORDER, m.get(Keys.ORDER) instanceof Number n ? n : 50L, Keys.CATEGORIES, cats);
        if (Files.isDirectory(f)) out.put(Keys.FOLDER, f.getFileName().toString());   // (2026-12-16) a pack kept as a folder, one file per shape
        return out;
    }

    // ------------------------------------------------------------ indexes (2026-12-09)
    private static final java.util.regex.Pattern LAYER = java.util.regex.Pattern.compile("data-desk-layer=\"([^\"]*)\"");
    private static final java.util.regex.Pattern COLOUR = java.util.regex.Pattern.compile("(?:fill|stroke)=\"(#[0-9a-fA-F]{3,6})\"");

    /** Each pack's index, from its .index.json when that is newer than the pack, else made now and written. */
    List<Object> indexes() throws IOException {
        List<Object> out = new ArrayList<>();
        Map<String, Object> all = null;
        for (Path f : dao.packFiles()) {
            String file = PackDao.fileName(f);
            Object kept = dao.keptIndex(f);
            if (kept != null) { out.add(kept); continue; }
            if (all == null) all = read();
            for (Map<String, Object> p : Util.maps(all.get(DrawingDeskKeys.PACKS))) if (Util.str(p, Keys.FILE).equals(file)) {
                Map<String, Object> idx = index(p);
                out.add(idx);
                dao.keepIndex(f, idx);
            }
        }
        return out;
    }

    private static Map<String, Object> index(Map<String, Object> p) {
        List<Object> cats = new ArrayList<>();
        for (Map<String, Object> c : Util.maps(p.get(Keys.CATEGORIES))) {
            List<Object> shapes = new ArrayList<>();
            for (Map<String, Object> sh : Util.maps(c.get(Keys.SHAPES))) {
                String svg = Util.str(sh, Keys.SVG);
                java.util.LinkedHashSet<String> layers = new java.util.LinkedHashSet<>(), colours = new java.util.LinkedHashSet<>();
                for (var m = LAYER.matcher(svg); m.find(); ) layers.add(m.group(1).isEmpty() ? "(the layer you're on)" : m.group(1));
                for (var m = COLOUR.matcher(svg); m.find() && colours.size() < 8; ) colours.add(m.group(1).toLowerCase());
                Map<String, Object> o = Util.obj(Keys.NAME, Util.str(sh, Keys.NAME));
                if (!Util.str(sh, Keys.DESCRIPTION).isBlank()) o.put(Keys.DESCRIPTION, Util.str(sh, Keys.DESCRIPTION));
                o.put(Keys.LAYERS, new ArrayList<>(layers));
                o.put(DrawingDeskKeys.COLORS, new ArrayList<>(colours));
                shapes.add(o);
            }
            cats.add(Util.obj(Keys.NAME, Util.str(c, Keys.NAME), DrawingDeskKeys.VIEW_BOX, Util.str(c, DrawingDeskKeys.VIEW_BOX), Keys.SHAPES, shapes));
        }
        return Util.obj(Keys.FILE, Util.str(p, Keys.FILE), Keys.NAME, Util.str(p, Keys.NAME), DrawingDeskKeys.FOR, p.get(DrawingDeskKeys.FOR), Keys.CATEGORIES, cats);
    }

    // ------------------------------------------------------------ finding by name
    static boolean named(Map<String, Object> p, String pack) {
        return Util.str(p, Keys.FILE).equalsIgnoreCase(pack) || Util.str(p, Keys.NAME).equalsIgnoreCase(pack) || Util.str(p, Keys.FILE).equalsIgnoreCase(pack + ".json");
    }

    /** What a wrong name gets: the names that are there, in that pack's category (or the categories, or the packs). */
    static String choices(Map<String, Object> packs, String pack, String category) {
        for (Map<String, Object> p : Util.maps(packs.get(DrawingDeskKeys.PACKS))) if (named(p, pack)) {
            for (Map<String, Object> c : Util.maps(p.get(Keys.CATEGORIES))) if (Util.str(c, Keys.NAME).equalsIgnoreCase(category))
                return " In " + pack + " → " + Util.str(c, Keys.NAME) + " there are: " + String.join(", ", Util.maps(c.get(Keys.SHAPES)).stream().map(x -> Util.str(x, Keys.NAME)).toList()) + ".";
            return " " + pack + " has the categories: " + String.join(", ", Util.maps(p.get(Keys.CATEGORIES)).stream().map(c -> Util.str(c, Keys.NAME)).toList()) + ".";
        }
        return " The packs: " + String.join(", ", Util.maps(packs.get(DrawingDeskKeys.PACKS)).stream().map(p -> Util.str(p, Keys.FILE).replaceFirst("\\.json$", "")).toList()) + ".";
    }

    /** (2026-12-24, found in a real run: right names asked of the wrong pack, four times) where else shapes of these names are, or "". */
    String elsewhere(List<?> names) throws IOException {
        List<String> found = new ArrayList<>();
        for (Map<String, Object> p : Util.maps(indexes())) for (Map<String, Object> c : Util.maps(p.get(Keys.CATEGORIES))) {
            List<String> here = Util.maps(c.get(Keys.SHAPES)).stream().map(x -> Util.str(x, Keys.NAME)).filter(x -> names.stream().anyMatch(n -> x.equalsIgnoreCase(String.valueOf(n)))).toList();
            if (!here.isEmpty()) found.add(Util.str(p, Keys.FILE).replaceFirst("\\.json$", "") + " → " + Util.str(c, Keys.NAME) + " → " + String.join(", ", here));
        }
        return found.isEmpty() ? "" : " It is here: " + String.join("; ", found) + ".";
    }

    static Map<String, Object> find(Map<String, Object> packs, String pack, String category, String shape) {
        for (Map<String, Object> p : Util.maps(packs.get(DrawingDeskKeys.PACKS))) {
            if (!named(p, pack)) continue;
            for (Map<String, Object> c : Util.maps(p.get(Keys.CATEGORIES))) if (Util.str(c, Keys.NAME).equalsIgnoreCase(category))
                for (Map<String, Object> sh : Util.maps(c.get(Keys.SHAPES))) if (Util.str(sh, Keys.NAME).equalsIgnoreCase(shape))
                    return Util.obj(Keys.NAME, Util.str(sh, Keys.NAME), Keys.CATEGORY, Util.str(c, Keys.NAME), DrawingDeskKeys.VIEW_BOX, Util.str(c, DrawingDeskKeys.VIEW_BOX),
                            Keys.DESCRIPTION, Util.str(sh, Keys.DESCRIPTION), Keys.SVG, Util.str(sh, Keys.SVG));
        }
        return null;
    }
}
