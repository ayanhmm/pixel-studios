package addontests.watermarks.unit;

import pixelstudios.addons.watermarks.service.WatermarkFolderServiceImpl;
import pixelstudios.addons.watermarks.service.WatermarkServiceImpl;
import pixelstudios.catalog.Brand;
import pixelstudios.http.Resp;
import pixelstudios.store.Store;
import pixelstudios.util.U;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: saving, sorting and deleting a watermark (and so its DAO), on an empty data folder. */
public final class WatermarkServicesTest {
    private WatermarkServicesTest() {}

    public static void run() {
        WatermarkServiceImpl marks = new WatermarkServiceImpl();
        WatermarkFolderServiceImpl folders = new WatermarkFolderServiceImpl();
        eq((long) marks.save(U.obj("id", "wm-none")).status(), 404L);
        Resp made = marks.save(U.obj("name", "Unit mark", "kind", "text", "text", " @unit ", "folder", "Logos"));
        eq((long) made.status(), 200L);
        String id = U.str(U.map(made.body()), "id");
        Map<String, Object> mark = Store.WATERMARKS.get(id);
        eq(mark.get("text"), "@unit");
        check(Files.isRegularFile(Brand.path(id)), "saved in its file");

        eq(folders.folders(), List.of("Logos"));
        eq((long) folders.save(U.obj("name", "Brand", "from", "Logos")).status(), 200L);
        eq(mark.get("folder"), "Brand");
        check(Files.isRegularFile(Brand.foldersPath()), "the folders are saved");
        eq((long) folders.save(U.obj("name", "Brand")).status(), 400L);
        eq((long) folders.delete("Brand").status(), 200L);
        eq(mark.get("folder"), "");

        eq((long) marks.await(mark, U.obj("site", "no-such-site")).status(), 400L);
        eq((long) marks.delete(mark).status(), 200L);
        check(!Store.WATERMARKS.containsKey(id) && !Files.exists(Brand.path(id)), "gone into Recently deleted");
    }
}
