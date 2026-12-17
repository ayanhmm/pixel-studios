package pixelstudios.store.dao;

import pixelstudios.store.Layout;
import pixelstudios.store.Store;
import java.nio.file.Path;

/** Where the sites the owner added, and what is kept about any site, are saved. */
public final class SiteDao {
    private SiteDao() {}

    /** The owner's own limit and icon for each site. */
    public static final EntryFolder SETTINGS = EntryFolder.at("site-settings");
    /** What came from each site, and when. */
    public static final EntryFolder USAGE = EntryFolder.at("site-usage");

    public static Path dir() { return Layout.dir("sites"); }

    public static Path file(String id) { return Store.customSitePath(id); }

    /** Where a site puts its watermark. */
    public static Path marksDir() { return Layout.dir("site-marks"); }

    public static Path marksFile(String id) { return Store.siteMarksPath(id); }

    /** The owner's own limit and icon for a site. */
    public static Path settingsDir() { return SETTINGS.dir(); }

    public static Path settingsFile(String id) { return SETTINGS.file(id); }

    /** What came from a site, and when. */
    public static Path usageDir() { return USAGE.dir(); }

    public static Path usageFile(String id) { return USAGE.file(id); }
}
