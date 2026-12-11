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

/** Unit tests: packs of ready-made shapes read, indexed, looked up and put together, from a folder of their own. */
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
