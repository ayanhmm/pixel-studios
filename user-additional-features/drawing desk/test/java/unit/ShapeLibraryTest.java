package addontests.drawingdesk.unit;

import pixelstudios.addons.drawingdesk.dao.PackDao;
import pixelstudios.addons.drawingdesk.service.ShapeLibraryServiceImpl;
import pixelstudios.config.Config;
import pixelstudios.http.Resp;
import pixelstudios.util.Json;
import pixelstudios.util.U;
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
            Files.writeString(pack, Json.write(U.obj("name", "Things", "for", List.of("object"),
                    "categories", List.of(U.obj("name", "Boxes", "viewBox", "0 0 10 10", "shapes", List.of(U.obj("name", "Box", "svg", svg)))))));
            Files.writeString(root.resolve("broken.json"), "not json");
            PackDao dao = new PackDao(() -> root);
            eq((long) dao.packFiles().size(), 2L);
            eq(dao.keptIndex(pack), null);

            ShapeLibraryServiceImpl shapes = new ShapeLibraryServiceImpl(dao);
            Map<String, Object> all = U.map(shapes.packs().body());
            eq((long) U.list(all.get("packs")).size(), 1L);
            eq((long) U.list(all.get("problems")).size(), 1L);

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
            Files.writeString(root.resolve("props").resolve("pack.json"), Json.write(U.obj("name", "Props", "for", List.of("object"),
                    "categories", List.of(U.obj("name", "Boxes", "viewBox", "0 0 10 10", "folder", "boxes"), U.obj("name", "Gone", "viewBox", "0 0 10 10", "folder", "gone")))));
            Files.writeString(folder.resolve("b-crate.json"), Json.write(U.obj("name", "Crate", "description", "A wooden crate.", "order", 20L, "svg", svg)));
            Files.writeString(folder.resolve("a-chest.json"), Json.write(U.obj("name", "Chest", "order", 10L, "svg", svg)));
            Files.writeString(folder.resolve("c-bad.json"), "{");
            Files.writeString(root.resolve("props.json"), Json.write(U.obj("name", "Old props", "categories", List.of())));
            Map<String, Object> again = U.map(shapes.packs().body());
            Map<String, Object> props = U.maps(again.get("packs")).stream().filter(p -> U.str(p, "file").equals("props.json")).findFirst().orElseThrow();
            eq(U.str(props, "name"), "Props");
            eq(U.str(props, "folder"), "props");
            List<Map<String, Object>> boxes = U.maps(U.maps(props.get("categories")).get(0).get("shapes"));
            eq(boxes.stream().map(b -> U.str(b, "name")).toList(), List.of("Chest", "Crate"));
            eq(U.str(boxes.get(1), "description"), "A wooden crate.");
            String problems = String.valueOf(again.get("problems"));
            check(problems.contains("c-bad.json") && problems.contains("“gone”") && problems.contains("props.json” is left out"), problems);
            Map<String, Object> one = U.map(shapes.shapes(Map.of("pack", "props", "category", "Boxes", "names", "Crate")).body());
            eq(U.str(U.maps(one.get("shapes")).get(0), "description"), "A wooden crate.");
            check(shapes.index("props").status() == 200 && Files.isRegularFile(root.resolve("props.index.json")), "a folder pack's index is kept beside it");
            check(String.valueOf(shapes.index("props").body()).contains("A wooden crate."), "with each shape's description");
            check(shapes.shapeList().stream().anyMatch(x -> U.str(x, "pack").equals("props") && U.str(x, "name").equals("Crate") && U.str(x, "description").equals("A wooden crate.")), "listed for search");

            Object piece = U.obj("pack", "things", "category", "Boxes", "shape", "Box", "colors", U.obj("#112233", "#445566"));
            Resp made = shapes.compose(U.obj("kind", "object", "save", false, "pieces", List.of(piece)));
            eq((long) made.status(), 200L);
            check(U.str(U.map(made.body()), "svg").contains("#445566"), made.body());
            eq((long) shapes.compose(U.obj("kind", "song")).status(), 400L);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
