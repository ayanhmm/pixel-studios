package addontests.drawingdesk.unit;

import pixelstudios.addons.drawingdesk.dao.PackDao;
import pixelstudios.addons.drawingdesk.service.ShapeLibraryServiceImpl;
import pixelstudios.config.Config;
import pixelstudios.http.Response;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: packs of ready-made shapes (a file, or a folder with one file per shape) read, indexed, looked up and put together, from a folder of their own. */
public final class ShapeLibraryTest {
    private ShapeLibraryTest() {}

    public static void run() {
        try {
            Path root = Files.createTempDirectory(Config.ud(), "packs-");
            String svg = "<svg xmlns=\"http://www.w3.org/2000/svg\"><g data-desk-layer=\"main\"><rect fill=\"#112233\" width=\"5\" height=\"5\"/></g></svg>";
            Path pack = root.resolve("things.json");
            Files.writeString(pack, Json.write(Util.obj("name", "Things", "for", List.of("object"),
                    "categories", List.of(Util.obj("name", "Boxes", "viewBox", "0 0 10 10", "shapes", List.of(Util.obj("name", "Box", "svg", svg)))))));
            Files.writeString(root.resolve("broken.json"), "not json");
            PackDao dao = new PackDao(() -> root);
            eq((long) dao.packFiles().size(), 2L);
            eq(dao.keptIndex(pack), null);

            ShapeLibraryServiceImpl shapes = new ShapeLibraryServiceImpl(dao);
            Map<String, Object> all = Util.map(shapes.packs().body());
            eq((long) Util.list(all.get("packs")).size(), 1L);
            eq((long) Util.list(all.get("problems")).size(), 1L);

            eq((long) shapes.index("").status(), 200L);
            check(Files.isRegularFile(root.resolve("things.index.json")), "the index is kept beside its pack");
            check(dao.keptIndex(pack) != null, "and used again");
            eq((long) dao.packFiles().size(), 2L);
            eq((long) shapes.index("nope").status(), 404L);

            eq((long) shapes.shapes(Map.of("pack", "things", "category", "Boxes", "names", "Box")).status(), 200L);
            eq((long) shapes.shapes(Map.of("pack", "things", "category", "Boxes", "names", "Nope")).status(), 404L);

            // (2026-12-16, owner) a pack as a folder, one file per shape: read like a pack file, named <folder>.json, its
            // shapes in their order, a broken shape named and left out; a file of the same name is left out for the folder
            Path folder = Files.createDirectories(root.resolve("props").resolve("boxes"));
            Files.writeString(root.resolve("props").resolve("pack.json"), Json.write(Util.obj("name", "Props", "for", List.of("object"),
                    "categories", List.of(Util.obj("name", "Boxes", "viewBox", "0 0 10 10", "folder", "boxes"), Util.obj("name", "Gone", "viewBox", "0 0 10 10", "folder", "gone")))));
            Files.writeString(folder.resolve("b-crate.json"), Json.write(Util.obj("name", "Crate", "description", "A wooden crate.", "order", 20L, "svg", svg)));
            Files.writeString(folder.resolve("a-chest.json"), Json.write(Util.obj("name", "Chest", "order", 10L, "svg", svg)));
            Files.writeString(folder.resolve("c-bad.json"), "{");
            Files.writeString(root.resolve("props.json"), Json.write(Util.obj("name", "Old props", "categories", List.of())));
            Map<String, Object> again = Util.map(shapes.packs().body());
            Map<String, Object> props = Util.maps(again.get("packs")).stream().filter(p -> Util.str(p, "file").equals("props.json")).findFirst().orElseThrow();
            eq(Util.str(props, "name"), "Props");
            eq(Util.str(props, "folder"), "props");
            List<Map<String, Object>> boxes = Util.maps(Util.maps(props.get("categories")).get(0).get("shapes"));
            eq(boxes.stream().map(b -> Util.str(b, "name")).toList(), List.of("Chest", "Crate"));
            eq(Util.str(boxes.get(1), "description"), "A wooden crate.");
            String problems = String.valueOf(again.get("problems"));
            check(problems.contains("c-bad.json") && problems.contains("“gone”") && problems.contains("props.json” is left out"), problems);
            Map<String, Object> one = Util.map(shapes.shapes(Map.of("pack", "props", "category", "Boxes", "names", "Crate")).body());
            eq(Util.str(Util.maps(one.get("shapes")).get(0), "description"), "A wooden crate.");
            check(shapes.index("props").status() == 200 && Files.isRegularFile(root.resolve("props.index.json")), "a folder pack's index is kept beside it");
            check(String.valueOf(shapes.index("props").body()).contains("A wooden crate."), "with each shape's description");
            check(shapes.shapeList().stream().anyMatch(x -> Util.str(x, "pack").equals("props") && Util.str(x, "name").equals("Crate") && Util.str(x, "description").equals("A wooden crate.")), "listed for search");

            // (2026-12-24) a right name asked of the wrong pack: the answer says where it is
            check(String.valueOf(shapes.shapes(Map.of("pack", "things", "category", "Boxes", "names", "Crate")).body()).contains("It is here: props → Boxes → Crate."), "where the shape is");
            check(String.valueOf(shapes.compose(Util.obj("kind", "object", "save", false, "pieces", List.of(Util.obj("pack", "things", "category", "Boxes", "shape", "crate")))).body()).contains("props → Boxes → Crate"), "in compose too");

            Object piece = Util.obj("pack", "things", "category", "Boxes", "shape", "Box", "colors", Util.obj("#112233", "#445566"));
            Response made = shapes.compose(Util.obj("kind", "object", "save", false, "pieces", List.of(piece)));
            eq((long) made.status(), 200L);
            check(Util.str(Util.map(made.body()), "svg").contains("#445566"), made.body());
            eq((long) shapes.compose(Util.obj("kind", "song")).status(), 400L);
            colours(shapes, folder);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** (2026-12-24, found in Auto-pilot's real runs) colours as a list of texts, one skin for every piece, and nothing ignored quietly. */
    private static void colours(ShapeLibraryServiceImpl shapes, Path folder) throws IOException {
        Files.writeString(folder.resolve("d-doll.json"), Json.write(Util.obj("name", "Doll", "order", 30L,
                "svg", "<svg xmlns=\"http://www.w3.org/2000/svg\"><g data-desk-layer=\"main\"><rect fill=\"#E3AD78\"/><rect fill=\"#c99567\"/><rect fill=\"#111111\"/><rect fill=\"#222222\"/></g></svg>")));
        String svg = Util.str(Util.map(shapes.compose(doll(List.of("#111111>#222222", "#222222 -> #333333"), "#8a5a3a")).body()), "svg");
        check(svg.contains("#8a5a3a") && !svg.toLowerCase().contains("#e3ad78") && !svg.contains("#c99567"), svg);
        check(svg.contains("\"#222222\"") && svg.contains("\"#333333\"") && !svg.contains("#111111"), "each colour is changed once: " + svg);
        Response bad = shapes.compose(doll(7L, ""));
        check(bad.status() == 400 && String.valueOf(bad.body()).contains("#old>#new"), bad.body());
        eq((long) shapes.compose(doll(null, "brown")).status(), 400L);
    }

    private static Map<String, Object> doll(Object colors, String skin) {
        return Util.obj("kind", "object", "save", false, "skin", skin, "pieces", List.of(Util.obj("pack", "props", "category", "Boxes", "shape", "Doll", "colors", colors)));
    }
}
