package pixelstudios.addons.explainerblocks.map.service;

import pixelstudios.config.Config;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * The map block's outlines (2026-12-13, the owner): GeoJSON files the owner puts in user-data/explainer-blocks/maps/ once,
 * by the guide's steps (Natural Earth's countries, states…; the studio downloads nothing). Lists them for the block's
 * form (routes: web/MapRoutes; the add-on serves the files); the map is then drawn into the scene as plain SVG, so a render needs no file.
 */
public final class MapOutlines {
    public static final long MOST_BYTES = 30L << 20;   // a file bigger than this isn't offered (too heavy for the page)

    private MapOutlines() {}

    public static Path dir() { return Config.ud().resolve("explainer-blocks").resolve("maps"); }

    /** [{name (the file's name without .geojson), url, size}], by name. */
    public static List<Map<String, Object>> list() throws IOException {
        List<Map<String, Object>> out = new ArrayList<>();
        if (!Files.isDirectory(dir())) return out;
        try (Stream<Path> s = Files.list(dir())) {
            for (Path p : s.sorted(Comparator.comparing(x -> x.getFileName().toString().toLowerCase())).toList()) {
                String f = p.getFileName().toString();
                if (!f.toLowerCase().endsWith(".geojson") || f.startsWith(".") || !Files.isRegularFile(p)) continue;
                long size = Files.size(p);
                if (size > MOST_BYTES) continue;
                String name = f.substring(0, f.length() - ".geojson".length());
                if (!name.matches("[A-Za-z0-9 _.-]{1,80}")) continue;   // what a video may name (ExplainerCheck)
                out.add(Util.obj("name", name, "url", "user-data/explainer-blocks/maps/" + f, "size", size));
                if (out.size() >= 200) break;
            }
        }
        return out;
    }
}
