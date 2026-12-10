package pixelstudios.app;

import pixelstudios.store.dao.CatalogDao;
import pixelstudios.store.dao.IdeaDao;
import pixelstudios.store.dao.ProjectDao;
import pixelstudios.store.dao.SiteDao;
import pixelstudios.store.dao.VideoDao;
import pixelstudios.catalog.Videos;
import pixelstudios.util.U;
import pixelstudios.store.StoreLoader;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.Store;
import pixelstudios.store.Layout;
import pixelstudios.config.Config;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.Library;
import pixelstudios.ai.Cutout;
import pixelstudios.catalog.Cards;
import pixelstudios.catalog.Story;
import java.util.Map;
import java.util.List;
import java.util.ArrayList;
import java.nio.file.Path;
import java.nio.file.Files;
import java.nio.file.DirectoryStream;
import java.io.IOException;

/** Reading everything in user-data/ when the studio starts. */
public final class StartUp {
    private StartUp() {}

    public static void loadAll() {
        Store.PROJECTS.clear();
        Store.REELS.clear();
        Store.CUSTOM_SITES.clear();
        Store.IDEAS.clear();
        Store.LAYOUT.clear();
        Store.SITE_MARKS.clear();
        Store.SITE_SHAPE_MARKS.clear();
        Store.SITE_TRIMS.clear();
        Store.WATERMARKS.clear();
        Store.WM_FOLDERS.clear();
        Store.SITE_SETTINGS.clear();
        Store.SITE_USAGE.clear();
        StoreLoader.loadDir(SiteDao.settingsDir(), "site", Store.SITE_SETTINGS, null);
        StoreLoader.loadDir(SiteDao.usageDir(), "site", Store.SITE_USAGE, null);
        Store.LIBRARY.clear();
        Store.AUDIO.clear();
        Store.IMAGES.clear();
        Store.VIDEOS.clear();
        StoreLoader.loadDir(CatalogDao.videosDir(), Store.VIDEOS);
        StoreLoader.loadDir(CatalogDao.audioDir(), Store.AUDIO);
        StoreLoader.loadDir(CatalogDao.imageEntriesDir(), Store.IMAGES);
        MediaDetails.dropSourceTags(Store.IMAGES, (id) -> Library.imageDir().resolve(id + ".json"));   // where it came from is its source now, not a tag
        MediaDetails.dropSourceTags(Store.AUDIO, (id) -> Library.audioDir().resolve(id + ".json"));
        MediaDetails.dropSourceTags(Store.VIDEOS, (id) -> Videos.dir().resolve(id + ".json"));
        Cutout.dropRemoverTags();   // a cut-out says who made it in its source, not a tag
        StoreLoader.loadDir(CatalogDao.captionsDir(), Store.LIBRARY);
        StoreLoader.loadDir(CatalogDao.watermarksDir(), Store.WATERMARKS);
        for (Path f : StoreLoader.sortedJson(SiteDao.marksDir())) {
            Map<String, Object> m = StoreFiles.readJson(f);
            if (m != null && U.truthy(m, "site")) {
                if (m.containsKey("areas")) Store.SITE_MARKS.put(U.str(m, "site"), U.list(m.get("areas")));
                if (m.get("by_shape") instanceof Map<?, ?> by && !by.isEmpty()) Store.SITE_SHAPE_MARKS.put(U.str(m, "site"), U.map(by));
                if (m.containsKey("times")) Store.SITE_TRIMS.put(U.str(m, "site"), U.obj("times", U.list(m.get("times"))));
                else if (m.containsKey("trim_start") || m.containsKey("trim_end"))
                    Store.SITE_TRIMS.put(U.str(m, "site"), U.obj("start", U.num(m, "trim_start"), "end", U.num(m, "trim_end")));
            }
        }
        Map<String, Object> wmf = StoreFiles.readJson(CatalogDao.watermarkFoldersFile());
        if (wmf != null) Store.WM_FOLDERS.addAll(U.list(wmf.get("folders")));
        Map<String, Object> lay = StoreFiles.readJson(ProjectDao.layoutFile());
        if (lay != null) Store.LAYOUT.putAll(U.clean(lay));
        StoreLoader.loadDir(IdeaDao.dir(), Store.IDEAS);
        for (Path f : StoreLoader.sortedJson(SiteDao.dir())) {
            Map<String, Object> s = StoreFiles.readJson(f);
            if (s != null && U.truthy(s, "id") && !Config.BUILTIN_SITES.containsKey(U.str(s, "id"))) {
                Map<String, Object> site = U.clean(s);
                Layout.renameKeys(site, "site");
                site.put("custom", true);
                Store.CUSTOM_SITES.put(U.str(s, "id"), site);
            }
        }
        for (Path f : StoreLoader.sortedJson(ProjectDao.dir())) {
            Map<String, Object> p = StoreFiles.readJson(f);
            if (p != null && U.truthy(p, "id")) { Map<String, Object> x = U.clean(p); Layout.renameKeys(x, "project"); Store.PROJECTS.put(U.str(p, "id"), x); }
        }
        List<Path> folders = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(VideoDao.root())) {
            for (Path d : ds) if (Files.isRegularFile(d.resolve("reel.json"))) folders.add(d);
        } catch (IOException ignored) { /* no reels yet */ }
        folders.sort(null);
        for (Path folder : folders) {
            Map<String, Object> r = StoreLoader.readReel(folder);
            if (r != null) Store.REELS.put(U.str(r, "id"), r);
        }
        Cards.migrate();   // older lists of Catalog videos → video cards
        Story.refsToImagesAll();   // "In this scene" ticks → each scene's Images
    }
}
