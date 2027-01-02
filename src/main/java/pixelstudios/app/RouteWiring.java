package pixelstudios.app;

import pixelstudios.ai.CardGenerationImpl;
import pixelstudios.ai.Models;
import pixelstudios.ai.api.CutoutService;
import pixelstudios.ai.api.GenerateService;
import pixelstudios.ai.api.IdeaService;
import pixelstudios.ai.api.ReviewService;
import pixelstudios.ai.api.ScoreService;
import pixelstudios.ai.service.CutoutServiceImpl;
import pixelstudios.ai.service.GenerateServiceImpl;
import pixelstudios.ai.service.CardQueueServiceImpl;
import pixelstudios.ai.api.CardQueueService;
import pixelstudios.queues.QueueServiceImpl;
import pixelstudios.queues.api.QueueService;
import pixelstudios.ai.service.IdeaServiceImpl;
import pixelstudios.ai.service.ReviewServiceImpl;
import pixelstudios.ai.service.ScoreServiceImpl;
import pixelstudios.bin.api.BinService;
import pixelstudios.bin.service.BinServiceImpl;
import pixelstudios.catalog.CatalogNeeds;
import pixelstudios.catalog.MediaStore;
import pixelstudios.catalog.api.AspectService;
import pixelstudios.catalog.api.AudioService;
import pixelstudios.catalog.api.MediaFindService;
import pixelstudios.catalog.api.CardLibraryService;
import pixelstudios.catalog.api.CatalogVideoService;
import pixelstudios.catalog.api.ImageDetailsService;
import pixelstudios.catalog.api.ImageDrawingService;
import pixelstudios.catalog.api.ImageService;
import pixelstudios.catalog.api.LibraryTabsService;
import pixelstudios.catalog.api.MovementService;
import pixelstudios.catalog.api.DeliveryService;
import pixelstudios.catalog.api.SoundCueService;
import pixelstudios.catalog.api.PoseService;
import pixelstudios.catalog.api.StoryService;
import pixelstudios.catalog.api.VariantAddService;
import pixelstudios.catalog.api.VariantEditService;
import pixelstudios.catalog.api.VariantService;
import pixelstudios.catalog.api.VideoCardService;
import pixelstudios.catalog.service.AspectServiceImpl;
import pixelstudios.catalog.service.AudioServiceImpl;
import pixelstudios.catalog.service.MediaFindServiceImpl;
import pixelstudios.catalog.service.CardLibraryServiceImpl;
import pixelstudios.catalog.service.CatalogVideoServiceImpl;
import pixelstudios.catalog.service.ImageDetailsServiceImpl;
import pixelstudios.catalog.service.ImageDrawingServiceImpl;
import pixelstudios.catalog.service.ImageServiceImpl;
import pixelstudios.catalog.service.LibraryTabsServiceImpl;
import pixelstudios.catalog.service.MovementServiceImpl;
import pixelstudios.catalog.service.DeliveryServiceImpl;
import pixelstudios.catalog.service.SoundCueServiceImpl;
import pixelstudios.catalog.service.PoseServiceImpl;
import pixelstudios.catalog.service.StoryServiceImpl;
import pixelstudios.catalog.service.VariantAddServiceImpl;
import pixelstudios.catalog.service.VariantEditServiceImpl;
import pixelstudios.catalog.service.VariantServiceImpl;
import pixelstudios.catalog.service.VideoCardServiceImpl;
import pixelstudios.connections.api.SiteExtrasService;
import pixelstudios.connections.api.SiteService;
import pixelstudios.connections.service.SiteExtrasServiceImpl;
import pixelstudios.connections.service.SiteServiceImpl;
import pixelstudios.http.Internal;
import pixelstudios.imports.api.ImportService;
import pixelstudios.imports.service.ImportServiceImpl;
import pixelstudios.instructions.Guides;
import pixelstudios.instructions.Instructions;
import pixelstudios.instructions.Styles;
import pixelstudios.instructions.api.InstructionService;
import pixelstudios.instructions.service.InstructionServiceImpl;
import pixelstudios.projects.api.ProjectService;
import pixelstudios.projects.api.ToProjectService;
import pixelstudios.projects.service.ProjectServiceImpl;
import pixelstudios.projects.service.ToProjectServiceImpl;
import pixelstudios.store.SiteData;
import pixelstudios.store.backup.BackupHooks;
import pixelstudios.store.backup.api.BackupService;
import pixelstudios.store.backup.service.BackupServiceImpl;
import pixelstudios.store.StoreFiles;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.templates.Templates;
import pixelstudios.templates.api.TemplateService;
import pixelstudios.templates.service.TemplateServiceImpl;
import pixelstudios.util.Lazy;
import pixelstudios.videos.ClipViewsImpl;
import pixelstudios.videos.api.BuildQueueService;
import pixelstudios.videos.api.CaptionLibraryService;
import pixelstudios.videos.api.CaptionService;
import pixelstudios.videos.api.ClipService;
import pixelstudios.videos.api.ClipVideoService;
import pixelstudios.videos.api.FinishedCheckService;
import pixelstudios.videos.api.SceneRenderService;
import pixelstudios.videos.api.SceneService;
import pixelstudios.videos.api.ThumbnailService;
import pixelstudios.videos.api.VideoService;
import pixelstudios.videos.api.VideoWarningService;
import pixelstudios.videos.service.BuildQueueServiceImpl;
import pixelstudios.videos.service.CaptionLibraryServiceImpl;
import pixelstudios.videos.service.CaptionServiceImpl;
import pixelstudios.videos.service.ClipServiceImpl;
import pixelstudios.videos.service.ClipVideoServiceImpl;
import pixelstudios.videos.service.FinishedCheckServiceImpl;
import pixelstudios.videos.service.SceneRenderServiceImpl;
import pixelstudios.videos.service.SceneServiceImpl;
import pixelstudios.videos.service.ScriptServiceImpl;
import pixelstudios.videos.api.ScriptService;
import pixelstudios.videos.service.ThumbnailServiceImpl;
import pixelstudios.videos.service.VideoServiceImpl;
import pixelstudios.videos.service.VideoWarningServiceImpl;
import pixelstudios.voices.VoicesNeeds;
import pixelstudios.web.Api;
import pixelstudios.web.AspectRoutes;
import pixelstudios.web.BackupRoutes;
import pixelstudios.web.BinRoutes;
import pixelstudios.web.BuildRoutes;
import pixelstudios.web.CaptionLibraryRoutes;
import pixelstudios.web.CaptionRoutes;
import pixelstudios.web.CardRoutes;
import pixelstudios.web.CatalogVideoRoutes;
import pixelstudios.web.ClipRoutes;
import pixelstudios.web.CutoutRoutes;
import pixelstudios.web.FinishedCheckRoutes;
import pixelstudios.web.GenerateRoutes;
import pixelstudios.web.QueueRoutes;
import pixelstudios.web.IdeaRoutes;
import pixelstudios.web.ImportRoutes;
import pixelstudios.web.InstructionRoutes;
import pixelstudios.web.MediaFindRoutes;
import pixelstudios.web.MediaRoutes;
import pixelstudios.web.MovementRoutes;
import pixelstudios.voices.DeliverySample;
import pixelstudios.voices.VoiceSampleSaving;
import pixelstudios.web.DeliveryRoutes;
import pixelstudios.web.SoundCueRoutes;
import pixelstudios.web.VoiceSampleRoutes;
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
import pixelstudios.web.ThumbnailRoutes;
import pixelstudios.web.ToProjectRoutes;
import pixelstudios.web.VariantRoutes;
import pixelstudios.web.WarningRoutes;
import java.util.function.Supplier;

/**
 * Gives each group of routes its services, and connects the hooks lower packages ask through (2026-12-17, out of
 * {@code Main}). Every service is handed over as a {@link Lazy#proxy}: it is made, and its class set up, at the first
 * request that needs it, so starting the studio doesn't prepare features nobody uses that day.
 */
final class RouteWiring {
    private RouteWiring() {}

    static void connect() {
        hooks();
        MediaRoutes.use(lazy(LibraryTabsService.class, LibraryTabsServiceImpl::new),
                lazy(AudioService.class, AudioServiceImpl::new),
                lazy(ImageService.class, ImageServiceImpl::new),
                lazy(ImageDetailsService.class, ImageDetailsServiceImpl::new),
                lazy(ImageDrawingService.class, ImageDrawingServiceImpl::new));
        MediaFindRoutes.use(lazy(MediaFindService.class, MediaFindServiceImpl::new));
        VariantRoutes.use(lazy(VariantService.class, VariantServiceImpl::new),
                lazy(VariantAddService.class, VariantAddServiceImpl::new),
                lazy(VariantEditService.class, VariantEditServiceImpl::new));
        MovementRoutes.use(lazy(MovementService.class, MovementServiceImpl::new));
        ProjectRoutes.use(lazy(ProjectService.class, ProjectServiceImpl::new));
        SiteRoutes.use(lazy(SiteService.class, SiteServiceImpl::new));
        ReelRoutes.use(lazy(VideoService.class, VideoServiceImpl::new));
        TemplateRoutes.use(lazy(TemplateService.class, TemplateServiceImpl::new));
        BinRoutes.use(lazy(BinService.class, BinServiceImpl::new));
        BuildRoutes.use(lazy(BuildQueueService.class, BuildQueueServiceImpl::new));
        FinishedCheckRoutes.use(lazy(FinishedCheckService.class, FinishedCheckServiceImpl::new));
        ClipRoutes.use(lazy(ClipService.class, ClipServiceImpl::new),
                lazy(SceneService.class, SceneServiceImpl::new),
                lazy(ClipVideoService.class, ClipVideoServiceImpl::new), lazy(ScriptService.class, ScriptServiceImpl::new));
        ThumbnailRoutes.use(lazy(ThumbnailService.class, ThumbnailServiceImpl::new));
        WarningRoutes.use(lazy(VideoWarningService.class, VideoWarningServiceImpl::new));
        CaptionRoutes.use(lazy(CaptionService.class, CaptionServiceImpl::new));
        ToProjectRoutes.use(lazy(ToProjectService.class, ToProjectServiceImpl::new));
        StoryRoutes.use(lazy(StoryService.class, StoryServiceImpl::new));
        ImportRoutes.use(lazy(ImportService.class, ImportServiceImpl::new));
        CutoutRoutes.use(lazy(CutoutService.class, CutoutServiceImpl::new));
        ScoreRoutes.use(lazy(ScoreService.class, ScoreServiceImpl::new));
        GenerateRoutes.use(lazy(GenerateService.class, GenerateServiceImpl::new));
        QueueService lines = new QueueServiceImpl();   // (2026-12-29) the waiting lines of work
        QueueRoutes.use(lines, lazy(CardQueueService.class, () -> new CardQueueServiceImpl(lines)));
        ReviewRoutes.use(lazy(ReviewService.class, ReviewServiceImpl::new));
        IdeaRoutes.use(lazy(IdeaService.class, IdeaServiceImpl::new));
        SceneRoutes.use(lazy(SceneRenderService.class, SceneRenderServiceImpl::new));
        SiteExtraRoutes.use(lazy(SiteExtrasService.class, SiteExtrasServiceImpl::new));
        CardRoutes.use(lazy(VideoCardService.class, VideoCardServiceImpl::new));
        CatalogVideoRoutes.use(lazy(CatalogVideoService.class, CatalogVideoServiceImpl::new));
        DeliveryRoutes.use(lazy(DeliveryService.class, DeliveryServiceImpl::new), new DeliverySample());
        SoundCueRoutes.use(lazy(SoundCueService.class, SoundCueServiceImpl::new));
        VoiceSampleRoutes.use(new VoiceSampleSaving());
        PoseRoutes.use(lazy(PoseService.class, PoseServiceImpl::new));
        AspectRoutes.use(lazy(AspectService.class, AspectServiceImpl::new));
        InstructionRoutes.use(lazy(InstructionService.class, InstructionServiceImpl::new),
                lazy(CardLibraryService.class, () -> new CardLibraryServiceImpl(Instructions.LIB)),
                lazy(CardLibraryService.class, () -> new CardLibraryServiceImpl(Styles.LIB)),
                lazy(CardLibraryService.class, () -> new CardLibraryServiceImpl(Guides.LIB)));
        BackupRoutes.use(lazy(BackupService.class, BackupServiceImpl::new));
        CaptionLibraryRoutes.use(lazy(CaptionLibraryService.class, CaptionLibraryServiceImpl::new));
    }

    /** Where a lower package needs something from a higher one, it owns a hook; these are set here. */
    private static void hooks() {
        Internal.use(StudioRoutes::locked);
        Api.useWatcherScans(Watcher.SCANS::get);
        CatalogNeeds.use(new CardGenerationImpl());
        CatalogNeeds.useTemplates(t -> StoreFiles.writeJson(Templates.templatePath(Util.str(t, Keys.ID)), t),
                b -> StoreFiles.writeJson(Templates.blockPath(Util.str(b, Keys.KIND), Util.str(b, Keys.ID)), b));
        BackupHooks.use(Templates::reload, MediaStore::writeIndex);   // a restore tells templates and the Catalog, so store calls neither
        VoicesNeeds.use(new ClipViewsImpl());
        SiteData.useLocalSites(Models::asSites);   // the models on this Mac are sites too (the locally hosted models add-on's)
    }

    private static <T> T lazy(Class<T> type, Supplier<? extends T> maker) { return Lazy.proxy(type, maker); }
}
