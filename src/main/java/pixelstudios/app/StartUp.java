package pixelstudios.app;

import pixelstudios.util.Keys;
import pixelstudios.store.dao.CatalogDao;
import pixelstudios.ai.api.IdeaStore;
import pixelstudios.store.dao.ProjectDao;
import pixelstudios.store.dao.SiteDao;
import pixelstudios.store.dao.VideoDao;
import pixelstudios.catalog.Videos;
import pixelstudios.util.Util;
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
            if (m != null && Util.truthy(m, Keys.SITE)) {
                if (m.containsKey(Keys.AREAS)) Store.putSiteMarks(Util.str(m, Keys.SITE), Util.list(m.get(Keys.AREAS)));
                if (m.get(Keys.BY_SHAPE) instanceof Map<?, ?> by && !by.isEmpty()) Store.putSiteShapeMarks(Util.str(m, Keys.SITE), Util.map(by));
                if (m.containsKey(Keys.TIMES)) Store.putSiteTrim(Util.str(m, Keys.SITE), Util.obj(Keys.TIMES, Util.list(m.get(Keys.TIMES))));
                else if (m.containsKey(Keys.TRIM_START) || m.containsKey(Keys.TRIM_END))
                    Store.putSiteTrim(Util.str(m, Keys.SITE), Util.obj(Keys.START, Util.num(m, Keys.TRIM_START), Keys.END, Util.num(m, Keys.TRIM_END)));
            }
        }
        Map<String, Object> wmf = StoreFiles.readJson(CatalogDao.watermarkFoldersFile());
        if (wmf != null) Store.setWatermarkFolders(Util.list(wmf.get(Keys.FOLDERS)));
        Map<String, Object> lay = StoreFiles.readJson(ProjectDao.layoutFile());
        if (lay != null) Store.putAllLayout(Util.clean(lay));
        IdeaStore.get().reread(null);   // (2027-01-02) the ideas are the IdeaStore's
        for (Path f : StoreLoader.sortedJson(SiteDao.dir())) {
            Map<String, Object> s = StoreFiles.readJson(f);
            if (s != null && Util.truthy(s, Keys.ID) && !Config.BUILTIN_SITES.containsKey(Util.str(s, Keys.ID))) {
                Map<String, Object> site = Util.clean(s);
                Layout.renameKeys(site, "site");
                site.put(Keys.CUSTOM, true);
                Store.putCustomSite(Util.str(s, Keys.ID), site);
            }
        }
        for (Path f : StoreLoader.sortedJson(ProjectDao.dir())) {
            Map<String, Object> p = StoreFiles.readJson(f);
            if (p != null && Util.truthy(p, Keys.ID)) { Map<String, Object> x = Util.clean(p); Layout.renameKeys(x, "project"); Store.putProject(Util.str(p, Keys.ID), x); }
        }
        List<Path> folders = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(VideoDao.root())) {
            for (Path d : ds) if (Files.isRegularFile(d.resolve("reel.json"))) folders.add(d);
        } catch (IOException ignored) { /* no reels yet */ }
        folders.sort(null);
        for (Path folder : folders) {
            Map<String, Object> r = StoreLoader.readReel(folder);
            if (r != null) Store.putReel(Util.str(r, Keys.ID), r);
        }
        Cards.migrate();   // older lists of Catalog videos → video cards
        Story.refsToImagesAll();   // "In this scene" ticks → each scene's Images
    }
}
