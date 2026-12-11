package pixelstudios.app;

import pixelstudios.util.Keys;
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
        Store.clearAll();
        StoreLoader.loadDir(SiteDao.settingsDir(), "site", Store::putSiteSettings, null);
        StoreLoader.loadDir(SiteDao.usageDir(), "site", Store::putSiteUsage, null);
        StoreLoader.loadDir(CatalogDao.videosDir(), Store::putVideo);
        StoreLoader.loadDir(CatalogDao.audioDir(), Store::putAudio);
        StoreLoader.loadDir(CatalogDao.imageEntriesDir(), Store::putImage);
        MediaDetails.dropSourceTags(Store.IMAGES, (id) -> Library.imageDir().resolve(id + ".json"));   // where it came from is its source now, not a tag
        MediaDetails.dropSourceTags(Store.AUDIO, (id) -> Library.audioDir().resolve(id + ".json"));
        MediaDetails.dropSourceTags(Store.VIDEOS, (id) -> Videos.dir().resolve(id + ".json"));
        Cutout.dropRemoverTags();   // a cut-out says who made it in its source, not a tag
        StoreLoader.loadDir(VideoDao.captionsDir(), Store::putCaptionCard);
        StoreLoader.loadDir(CatalogDao.watermarksDir(), Store::putWatermark);
        for (Path f : StoreLoader.sortedJson(SiteDao.marksDir())) {
            Map<String, Object> m = StoreFiles.readJson(f);
            if (m != null && U.truthy(m, Keys.SITE)) {
                if (m.containsKey(Keys.AREAS)) Store.putSiteMarks(U.str(m, Keys.SITE), U.list(m.get(Keys.AREAS)));
                if (m.get(Keys.BY_SHAPE) instanceof Map<?, ?> by && !by.isEmpty()) Store.putSiteShapeMarks(U.str(m, Keys.SITE), U.map(by));
                if (m.containsKey(Keys.TIMES)) Store.putSiteTrim(U.str(m, Keys.SITE), U.obj(Keys.TIMES, U.list(m.get(Keys.TIMES))));
                else if (m.containsKey(Keys.TRIM_START) || m.containsKey(Keys.TRIM_END))
                    Store.putSiteTrim(U.str(m, Keys.SITE), U.obj(Keys.START, U.num(m, Keys.TRIM_START), Keys.END, U.num(m, Keys.TRIM_END)));
            }
        }
        Map<String, Object> wmf = StoreFiles.readJson(CatalogDao.watermarkFoldersFile());
        if (wmf != null) Store.setWatermarkFolders(U.list(wmf.get(Keys.FOLDERS)));
        Map<String, Object> lay = StoreFiles.readJson(ProjectDao.layoutFile());
        if (lay != null) Store.putAllLayout(U.clean(lay));
        StoreLoader.loadDir(IdeaDao.dir(), Store::putIdea);
        for (Path f : StoreLoader.sortedJson(SiteDao.dir())) {
            Map<String, Object> s = StoreFiles.readJson(f);
            if (s != null && U.truthy(s, Keys.ID) && !Config.BUILTIN_SITES.containsKey(U.str(s, Keys.ID))) {
                Map<String, Object> site = U.clean(s);
                Layout.renameKeys(site, "site");
                site.put(Keys.CUSTOM, true);
                Store.putCustomSite(U.str(s, Keys.ID), site);
            }
        }
        for (Path f : StoreLoader.sortedJson(ProjectDao.dir())) {
            Map<String, Object> p = StoreFiles.readJson(f);
            if (p != null && U.truthy(p, Keys.ID)) { Map<String, Object> x = U.clean(p); Layout.renameKeys(x, "project"); Store.putProject(U.str(p, Keys.ID), x); }
        }
        List<Path> folders = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(VideoDao.root())) {
            for (Path d : ds) if (Files.isRegularFile(d.resolve("reel.json"))) folders.add(d);
        } catch (IOException ignored) { /* no reels yet */ }
        folders.sort(null);
        for (Path folder : folders) {
            Map<String, Object> r = StoreLoader.readReel(folder);
            if (r != null) Store.putReel(U.str(r, Keys.ID), r);
        }
        Cards.migrate();   // older lists of Catalog videos → video cards
        Story.refsToImagesAll();   // "In this scene" ticks → each scene's Images
    }
}
