package pixelstudios.app;

import pixelstudios.util.Keys;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;
import pixelstudios.addons.AddOns;
import pixelstudios.ai.CardGenerationImpl;
import pixelstudios.ai.LocalModels;
import pixelstudios.ai.ModelRunner;
import pixelstudios.ai.service.CutoutServiceImpl;
import pixelstudios.ai.service.GenerateServiceImpl;
import pixelstudios.ai.service.IdeaServiceImpl;
import pixelstudios.ai.service.LocalModelServiceImpl;
import pixelstudios.ai.service.ReviewServiceImpl;
import pixelstudios.ai.service.ScoreServiceImpl;
import pixelstudios.bin.service.BinServiceImpl;
import pixelstudios.catalog.Aspects;
import pixelstudios.catalog.CatalogNeeds;
import pixelstudios.catalog.MediaStore;
import pixelstudios.store.backup.BackupHooks;
import pixelstudios.catalog.Movements;
import pixelstudios.catalog.Poses;
import pixelstudios.catalog.Transparency;
import pixelstudios.catalog.VariantsFromCutouts;
import pixelstudios.catalog.service.AspectServiceImpl;
import pixelstudios.catalog.service.AudioServiceImpl;
import pixelstudios.catalog.service.CardLibraryServiceImpl;
import pixelstudios.catalog.service.CatalogVideoServiceImpl;
import pixelstudios.catalog.service.ImageDetailsServiceImpl;
import pixelstudios.catalog.service.ImageDrawingServiceImpl;
import pixelstudios.catalog.service.ImageServiceImpl;
import pixelstudios.catalog.service.LibraryTabsServiceImpl;
import pixelstudios.catalog.service.MovementServiceImpl;
import pixelstudios.catalog.service.PoseServiceImpl;
import pixelstudios.catalog.service.StoryServiceImpl;
import pixelstudios.catalog.service.VariantAddServiceImpl;
import pixelstudios.catalog.service.VariantEditServiceImpl;
import pixelstudios.catalog.service.VariantServiceImpl;
import pixelstudios.catalog.service.VideoCardServiceImpl;
import pixelstudios.config.Config;
import pixelstudios.connections.Posts;
import pixelstudios.connections.Sites;
import pixelstudios.connections.service.SiteExtrasServiceImpl;
import pixelstudios.connections.service.SiteServiceImpl;
import pixelstudios.http.Internal;
import pixelstudios.imports.service.ImportServiceImpl;
import pixelstudios.instructions.Guides;
import pixelstudios.instructions.Instructions;
import pixelstudios.instructions.Styles;
import pixelstudios.instructions.service.InstructionServiceImpl;
import pixelstudios.projects.service.ProjectServiceImpl;
import pixelstudios.projects.service.ToProjectServiceImpl;
import pixelstudios.store.Accounts;
import pixelstudios.store.ClipNames;
import pixelstudios.store.SiteData;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreSaves;
import pixelstudios.store.backup.service.BackupServiceImpl;
import pixelstudios.templates.Facing;
import pixelstudios.templates.Templates;
import pixelstudios.templates.service.TemplateServiceImpl;
import pixelstudios.util.U;
import pixelstudios.videos.Builder;
import pixelstudios.videos.ClipViewsImpl;
import pixelstudios.videos.Media;
import pixelstudios.videos.service.BuildQueueServiceImpl;
import pixelstudios.videos.service.FinishedCheckServiceImpl;
import pixelstudios.videos.service.CaptionServiceImpl;
import pixelstudios.videos.service.ClipServiceImpl;
import pixelstudios.videos.service.ClipVideoServiceImpl;
import pixelstudios.videos.service.SceneRenderServiceImpl;
import pixelstudios.videos.service.SceneServiceImpl;
import pixelstudios.videos.service.ThumbnailServiceImpl;
import pixelstudios.videos.service.VideoServiceImpl;
import pixelstudios.voices.VoiceRetime;
import pixelstudios.voices.VoicesNeeds;
import pixelstudios.web.Api;
import pixelstudios.web.AspectRoutes;
import pixelstudios.web.BackupRoutes;
import pixelstudios.videos.service.CaptionLibraryServiceImpl;
import pixelstudios.web.CaptionLibraryRoutes;
import pixelstudios.web.BinRoutes;
import pixelstudios.web.BuildRoutes;
import pixelstudios.web.CaptionRoutes;
import pixelstudios.web.CardRoutes;
import pixelstudios.web.CatalogVideoRoutes;
import pixelstudios.web.ClipRoutes;
import pixelstudios.web.CutoutRoutes;
import pixelstudios.web.FinishedCheckRoutes;
import pixelstudios.web.GenerateRoutes;
import pixelstudios.web.HttpDoor;
import pixelstudios.web.IdeaRoutes;
import pixelstudios.web.ImportRoutes;
import pixelstudios.web.InstructionRoutes;
import pixelstudios.web.LocalModelRoutes;
import pixelstudios.web.MediaRoutes;
import pixelstudios.web.MovementRoutes;
import pixelstudios.web.PoseRoutes;
import pixelstudios.web.ProjectRoutes;
import pixelstudios.web.ReelRoutes;
import pixelstudios.web.ReviewRoutes;
import pixelstudios.web.SceneRoutes;
import pixelstudios.web.ScoreRoutes;
import pixelstudios.web.SiteExtraRoutes;
import pixelstudios.web.SiteRoutes;
import pixelstudios.web.StoryRoutes;
import pixelstudios.web.StudioRoutes;
import pixelstudios.web.TemplateRoutes;
import pixelstudios.web.ThumbRoutes;
import pixelstudios.web.ToProjectRoutes;
import pixelstudios.web.Uploads;
import pixelstudios.web.VariantRoutes;

/**
 * Pixel Studios: a small local web app for making AI videos from free sites and publishing them
 * to Instagram (Reels) and YouTube (Shorts and normal videos).
 *
 * <p>Run ./run.sh (builds on first start), then open http://127.0.0.1:&lt;port from configs/server/server.json&gt;.
 * Needs only Java 21+ and ffmpeg/ffprobe (Homebrew). No libraries.
 */
public final class Main {
    private Main() {}

    public static void main(String[] args) throws Exception {
        FeatureWiring.files();   // first: features ask each other where files are
        Config.load();
        Internal.use(StudioRoutes::locked);
        Api.useWatcherScans(Watcher.SCANS::get);
        CatalogNeeds.use(new CardGenerationImpl());
        BackupHooks.use(Templates::reload, MediaStore::writeIndex);   // a restore tells templates and the Catalog, so store calls neither
        MediaRoutes.use(new LibraryTabsServiceImpl(),
                new AudioServiceImpl(),
                new ImageServiceImpl(),
                new ImageDetailsServiceImpl(),
                new ImageDrawingServiceImpl());
        VariantRoutes.use(new VariantServiceImpl(), new VariantAddServiceImpl(), new VariantEditServiceImpl());
        MovementRoutes.use(new MovementServiceImpl());
        ProjectRoutes.use(new ProjectServiceImpl());
        SiteRoutes.use(new SiteServiceImpl());
        VoicesNeeds.use(new ClipViewsImpl());
        ReelRoutes.use(new VideoServiceImpl());
        TemplateRoutes.use(new TemplateServiceImpl());
        BinRoutes.use(new BinServiceImpl());
        BuildRoutes.use(new BuildQueueServiceImpl());
        FinishedCheckRoutes.use(new FinishedCheckServiceImpl());
        ClipRoutes.use(new ClipServiceImpl(), new SceneServiceImpl(), new ClipVideoServiceImpl());
        ThumbRoutes.use(new ThumbnailServiceImpl());
        CaptionRoutes.use(new CaptionServiceImpl());
        ToProjectRoutes.use(new ToProjectServiceImpl());
        StoryRoutes.use(new StoryServiceImpl());
        ImportRoutes.use(new ImportServiceImpl());
        CutoutRoutes.use(new CutoutServiceImpl());
        ScoreRoutes.use(new ScoreServiceImpl());
        GenerateRoutes.use(new GenerateServiceImpl());
        ReviewRoutes.use(new ReviewServiceImpl());
        IdeaRoutes.use(new IdeaServiceImpl());
        LocalModelRoutes.use(new LocalModelServiceImpl());
        SceneRoutes.use(new SceneRenderServiceImpl());
        SiteExtraRoutes.use(new SiteExtrasServiceImpl());
        CardRoutes.use(new VideoCardServiceImpl());
        CatalogVideoRoutes.use(new CatalogVideoServiceImpl());
        PoseRoutes.use(new PoseServiceImpl());
        AspectRoutes.use(new AspectServiceImpl());
        InstructionRoutes.use(new InstructionServiceImpl(),
                new CardLibraryServiceImpl(Instructions.LIB),
                new CardLibraryServiceImpl(Styles.LIB),
                new CardLibraryServiceImpl(Guides.LIB));
        BackupRoutes.use(new BackupServiceImpl());
        CaptionLibraryRoutes.use(new CaptionLibraryServiceImpl());
        SiteData.useLocalSites(LocalModels::asSites);   // the models on this Mac are sites too
        for (String tool : List.of("ffmpeg", "ffprobe")) {
            if (U.run(tool, "-version").code() != 0) {
                System.err.println(tool + " not found. Install it with:  brew install ffmpeg");
                System.exit(1);
            }
        }
        StoreSaves.seedDefaults();
        if (!Config.tool()) Accounts.migrateSingleConnections();   // one Instagram/YouTube connection each -> accounts
        Config.useData(Config.ud().toRealPath());   // the true path (macOS /var is a link to /private/var)
        StartUp.loadAll();
        Uploads.dropStale();
        AddOns.load();   // (2026-12-03) the add-ons in user-additional-features/ (the voice studio, the drawing desk)
        AddOns.start();
        if (!Config.tool()) synchronized (Store.LOCK) {   // (one tool on its own: none of this applies)
            Media.dropCroppedCopies();   // cropping now happens at Build
            VariantsFromCutouts.fromCutouts();   // (2026-12-03) pictures without their background are a variant of their picture now
            Templates.load();
            Facing.convert();   // (2026-12-03) the second character's automatic turn written out, once, so nothing turns
            ClipNames.migrate();   // (2026-12-08) unnamed clips keep the label they showed, once, so reordering never renames them
            for (Map<String, Object> reel : Store.REELS.values()) Media.ensureProbed(reel);   // length and size of every clip, saved
            for (Map<String, Object> reel : Store.REELS.values()) if (VoiceRetime.dropFingerprintWords(reel)) StoreSaves.saveReel(reel);   // (2026-12-02) wrong subtitle timings from a bug
            for (Map<String, Object> reel : Store.REELS.values())
                for (Map<String, Object> clip : U.maps(reel.get(Keys.CLIPS)))
                    if (U.str(clip, Keys.STATUS).equals("processing") && U.truthy(clip, Keys.ORIGINAL)) Media.reprocess(reel, clip);   // interrupted last time: redo
        }
        if (Config.tool()) {   // (2026-12-03) one tool on its own (its start.sh): what it uses, nothing written at start
            synchronized (Store.LOCK) { Movements.load(); Aspects.load(); Poses.load(); }
            if (Config.toolName().equals("drawing-desk")) Transparency.start();
            System.out.println("Only " + Config.toolName() + " (its own user-data/ keeps only what it uses)");
        } else {
        synchronized (Store.LOCK) { Accounts.linkMigrated(); }
        Posts.markInterrupted();
        Sites.startClock();
        synchronized (Store.LOCK) { MediaStore.writeIndex(); }   // user-data/media/image-index.json, up to date from the start
        synchronized (Store.LOCK) { Instructions.load(); Styles.load(); Guides.load(); Movements.load(); Aspects.load(); Poses.load(); }   // and user-data/work/user-instructions.md, up to date
        synchronized (Store.LOCK) { Movements.splitTypes(); }   // (once, 2026-12-03) 2D and 3D movements part ways
        LocalModels.load();
        ModelRunner.startWatching();
        Posts.startClock();   // scheduled posts: sent by the publishing add-on, or marked failed without it
        Watcher.start();
        Builder.start();   // the build queue: a build stopped by the last quit goes first in line again
        Transparency.start();   // saved pictures not yet looked at: with or without a background (once)
        }
        StoreChanges.startAutosave();
        Runtime.getRuntime().addShutdownHook(new Thread(StoreChanges::flush));   // Ctrl+C or a normal stop saves what's waiting
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", Config.port()), 0);
        // (code review 2026-12-08 #44) Requests that change something (POST and the rest) can wait a long time (a build
        // with wait=1, a scene rendering, a voice or score waiting its turn on a model, the folder window): they run on
        // their own pool, which grows as needed, so the 16 threads for reading (the page's state, files) are never all
        // taken, and Save or Cancel always gets a thread. The answers are the same.
        java.util.concurrent.ExecutorService changes = Executors.newCachedThreadPool(r -> { Thread t = new Thread(r, "request"); t.setDaemon(true); return t; });
        server.createContext("/", ex -> {
            String m = ex.getRequestMethod().toUpperCase(Locale.ROOT);
            if (m.equals("GET") || m.equals("HEAD")) HttpDoor.handle(ex); else changes.execute(() -> HttpDoor.handle(ex));
        });
        server.setExecutor(Executors.newFixedThreadPool(16, r -> { Thread t = new Thread(r); t.setDaemon(true); return t; }));
        server.start();
        String url = Config.siteUrl();
        System.out.println("Pixel Studios running at " + url + "   user data: " + Config.ud() + "   (Ctrl+C to stop)");
        if (List.of(args).contains("--open")) U.daemon(() -> { U.sleep(0.8); U.run("open", url); });
    }
}
