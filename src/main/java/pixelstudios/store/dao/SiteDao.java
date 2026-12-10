package pixelstudios.store.dao;

import pixelstudios.store.Layout;
import pixelstudios.store.Store;
import java.nio.file.Path;

/** Where the sites the owner added, and what is kept about any site, are saved. */
public final class SiteDao {
    private SiteDao() {}

    public static Path dir() { return Layout.dir("sites"); }

    public static Path file(String id) { return Store.customSitePath(id); }

    /** Where a site puts its watermark. */
    public static Path marksDir() { return Layout.dir("site-marks"); }

    public static Path marksFile(String id) { return Store.siteMarksPath(id); }

    /** The owner's own limit and icon for a site. */
    public static Path settingsDir() { return Layout.dir("site-settings"); }

    public static Path settingsFile(String id) { return settingsDir().resolve(id + ".json"); }

    /** What came from a site, and when. */
    public static Path usageDir() { return Layout.dir("site-usage"); }

    public static Path usageFile(String id) { return usageDir().resolve(id + ".json"); }
}
