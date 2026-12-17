package pixelstudios.addons.watermarks.dao;

import pixelstudios.addons.watermarks.api.WatermarkKeys;
import pixelstudios.util.Keys;
import pixelstudios.catalog.Brand;
import pixelstudios.catalog.Images;
import pixelstudios.store.Bin;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreFiles;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Writing the saved watermarks and their folders (where they are is the studio's {@link Brand}). */
public final class WatermarkDao {
    private WatermarkDao() {}

    public static void save(Map<String, Object> mark) { StoreFiles.writeJson(Brand.path(Util.str(mark, Keys.ID)), mark); }

    public static void saveFolders(List<String> list) {
        StoreFiles.writeJson(Brand.foldersPath(), Util.obj(Keys.FOLDERS, new ArrayList<Object>(list)));
    }

    /** Its file and picture into Recently deleted. */
    public static void toBin(Map<String, Object> mark) {
        Bin.put(WatermarkKeys.WATERMARK, Util.str(mark, Keys.NAME), java.util.Arrays.asList(Brand.path(Util.str(mark, Keys.ID)), Images.picture(Util.str(mark, Keys.IMAGE))), Util.obj(Keys.ID, Util.str(mark, Keys.ID)));
        StoreChanges.touch(Brand.path(Util.str(mark, Keys.ID)));
    }
}
