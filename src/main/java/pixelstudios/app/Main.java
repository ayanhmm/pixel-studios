package pixelstudios.app;

import pixelstudios.util.Desktop;
import java.util.List;
import pixelstudios.addons.AddOns;
import pixelstudios.catalog.PageMenus;
import pixelstudios.config.Config;
import pixelstudios.store.Accounts;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreSaves;
import pixelstudios.store.dao.SettingsDao;
import pixelstudios.util.Log;
import pixelstudios.util.Util;
import pixelstudios.web.Uploads;

/**
 * Pixel Studios: a small local web app for making AI videos from free sites and publishing them
 * to Instagram (Reels) and YouTube (Shorts and normal videos).
 *
 * <p>Run ./run.sh (builds on first start), then open http://127.0.0.1:&lt;port from configs/server/server.json&gt;.
 * Needs only Java 21+ and ffmpeg/ffprobe (Homebrew). No libraries.
 *
 * <p>(2026-12-17) Start-up reads as a list of steps; each step lives in its own class in this package, in the same
 * order as before: {@link RouteWiring}, {@link RequiredTools}, {@link StartUp}, {@link OneTimeFixes},
 * {@link BackgroundJobs}, {@link WebServer}.
 */
public final class Main {
    private Main() {}

    public static void main(String[] args) throws Exception {
        FeatureWiring.files();   // first: features ask each other where files are
        Config.load();
        Log.level(Config.logLevel());   // "log_level" in server.json (PIXEL_STUDIOS_LOG_LEVEL wins)
        RouteWiring.connect();
        RequiredTools.checkOrExit();
        StoreSaves.seedDefaults();
        if (!Config.tool()) Accounts.migrateSingleConnections();   // one Instagram/YouTube connection each -> accounts
        Config.useData(Config.ud().toRealPath());   // the true path (macOS /var is a link to /private/var)
        if (!Config.tool()) Log.toFolder(SettingsDao.logsDir());   // user-data/logs/studio.0.log (a tool on its own writes nothing at start)
        StartUp.loadAll();
        PageMenus.logProblems();   // (2027-01-02) what is wrong in configs/lists/page-menus.json, named in the log
        pixelstudios.config.ColourThemes.logProblems();   // (2027-01-02) and in colour-themes.json, limits.json and fonts.json
        pixelstudios.config.Limits.logProblems();
        pixelstudios.config.Fonts.all();
        Uploads.dropStale();
        AddOns.load();   // (2026-12-03) the add-ons in user-additional-features/ (the voice studio, the drawing desk)
        AddOns.start();
        pixelstudios.scenes.VideoDefaults.load();   // (2027-01-02) configs/lists/video-defaults.json, checked once the templates and add-ons are in
        if (!Config.tool()) synchronized (Store.LOCK) { OneTimeFixes.run(); }   // (one tool on its own: none of this applies)
        BackgroundJobs.start();
        StoreChanges.startAutosave();
        Runtime.getRuntime().addShutdownHook(new Thread(StoreChanges::flush));   // Ctrl+C or a normal stop saves what's waiting
        WebServer.start();
        String url = Config.siteUrl();
        Log.info("Pixel Studios running at " + url + "   user data: " + Config.ud() + "   (Ctrl+C to stop)");
        if (List.of(args).contains("--open")) Util.daemon(() -> { Util.sleep(0.8); Desktop.page(url); });
    }
}
