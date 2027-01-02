package testsupport.unit;

import pixelstudios.app.FeatureWiring;
import addontests.audiobridge.unit.AudioBridgeBeatsTest;
import addontests.audiobridge.unit.AudioBridgeCutsTest;
import addontests.autopilot.unit.AutopilotUnitTests;
import addontests.covermaker.unit.CoverTemplatesTest;
import addontests.covermaker.unit.CoverValidatorsTest;
import addontests.drawingdesk.unit.ShapeLibraryTest;
import addontests.semanticsearch.unit.IndexStoreTest;
import addontests.devtests.unit.DevTestStudioTest;
import addontests.studiopacks.unit.StudioPacksTest;
import addontests.filmeditor.unit.FilmDaoTest;
import addontests.filmeditor.unit.FilmServicesTest;
import addontests.filmeditor.unit.FilmValidationTest;
import addontests.localmodels.unit.ModelRunnerTest;
import addontests.localmodels.unit.ModelRolesTest;
import addontests.localmodels.unit.OfferedModelsTest;
import addontests.player3d.unit.ModelServiceTest;
import addontests.player3d.unit.ModelValidatorTest;
import addontests.player3d.unit.Lists3dTest;
import addontests.publishing.instagram.unit.InstagramUnitTest;
import addontests.publishing.unit.PublishingServicesTest;
import addontests.publishing.unit.PublishingValidatorsTest;
import addontests.publishing.youtube.unit.YouTubeUnitTest;
import addontests.voicestudio.unit.MusicBedBeatTest;
import addontests.voicestudio.unit.ReadyMadesTest;
import addontests.voicestudio.unit.VoiceStudioDaoTest;
import addontests.voicestudio.unit.VoiceStudioServicesTest;
import addontests.voicestudio.unit.VoiceStudioValidatorsTest;
import addontests.watermarks.unit.WatermarkServicesTest;
import addontests.watermarks.unit.WatermarkValidatorTest;
import pixelstudios.ai.CutoutCleanTest;
import pixelstudios.catalog.AccuracyTest;
import pixelstudios.catalog.AlertsTest;
import pixelstudios.catalog.ImageWarningsTest;
import pixelstudios.catalog.MediaFindTest;
import pixelstudios.catalog.SoundTriggersTest;
import pixelstudios.catalog.validation.CatalogValidatorsTest;
import pixelstudios.config.Config;
import pixelstudios.connections.service.SiteServiceImplTest;
import pixelstudios.connections.validation.SiteValidatorsTest;
import pixelstudios.lipsync.LipSyncTest;
import pixelstudios.scenes.TimeMarksTest;
import pixelstudios.scenes.script.SceneScriptTest;
import pixelstudios.templates.MemberMomentsTest;
import pixelstudios.voices.WordTimingTest;
import pixelstudios.voices.SmallEchoTest;
import pixelstudios.util.MacTurnTest;
import pixelstudios.projects.validation.ProjectValidatorsTest;
import pixelstudios.store.ChangedItemsTest;
import pixelstudios.store.dao.DaoPathsTest;
import pixelstudios.util.ImageToolTest;
import pixelstudios.util.JsonStreamTest;
import pixelstudios.util.NetTest;
import pixelstudios.util.LogTest;
import pixelstudios.app.DownloadAddressTest;
import pixelstudios.util.ComputerTest;
import pixelstudios.util.InsideTest;
import pixelstudios.videos.FilterPathTest;
import pixelstudios.util.SlowToolsTest;
import pixelstudios.util.WordSearchTest;
import pixelstudios.util.LazyTest;
import pixelstudios.http.RoutesTest;
import pixelstudios.videos.validation.ProgressReportValidatorTest;
import pixelstudios.videos.AudioMixTest;
import pixelstudios.videos.BuildSignatureTest;
import addontests.filmeditor.unit.FilmExportEqualiserTest;
import pixelstudios.web.FileServingTest;
import testsupport.helpers.TestContext;
import testsupport.helpers.Group;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/** The unit group: the tests under src/test/java/pixelstudios/ and in the add-ons' test/java/unit/ folders that call the studio's classes directly. They use no
 *  running studio, only an empty data folder of their own. */
public final class UnitGroups {
    private UnitGroups() {}

    public static void register(Map<String, Group> groups) {
        groups.put("unit", UnitGroups::unit);
    }

    static void unit(TestContext ctx) throws Exception {
        Path before = Config.ud(), data = Files.createTempDirectory(ctx.tmp(), "unit-");
        Config.useData(data.toRealPath());
        java.nio.file.Path appBefore = Config.app();   // (2027-01-01) the shared lists (configs/lists/: the warnings' words) are read from the repo
        if (appBefore == null) Config.useApp(testsupport.helpers.TestEnvironment.ROOT);
        FeatureWiring.files();
        try {
            DaoPathsTest.run();
            pixelstudios.config.ConfigSourceTest.run();
            pixelstudios.config.SourceListTest.run();   // (2027-01-02) where a Catalog item came from: sources.json and each library's own
            pixelstudios.catalog.LibraryFiltersTest.run();   // (2027-01-02) the online libraries' search filters, each in its own folder
            pixelstudios.connections.GraphicsTest.run();   // (2027-01-02) every picture named is in static/graphics/ or an add-on's logos/; every built-in connection names its logo
            pixelstudios.config.LimitsTest.run();   // (2027-01-02) limits.json: each limit once, read by the page and the server
            pixelstudios.config.FontsTest.run();   // (2027-01-02) fonts.json: one list of fonts for the page and the server
            pixelstudios.config.ColourThemesTest.run();   // (2027-01-02) colour-themes.json: the ready colour themes
            pixelstudios.scenes.VideoDefaultsTest.run();   // (2027-01-02) video-defaults.json: what a new video starts from
            pixelstudios.scenes.LanguagesTest.run();   // (2027-01-02) languages.json: the languages the server allows and the page offers
            pixelstudios.config.CardFilesTest.run();   // (2027-01-02) built-in Catalog cards as files (configs/catalog/)
            pixelstudios.ai.IdeaStoreTest.run();   // (2027-01-02) the ideas' store: on files and in memory, the same rules   // (2027-01-02) the configs through one source: files and memory alike
            pixelstudios.connections.KeysFileTest.run();   // (2027-01-01) every connection's key in one file
            SiteValidatorsTest.run();
            SiteServiceImplTest.run();
            CatalogValidatorsTest.run();
            MediaFindTest.run();   // (2026-12-28) the paged search reads a search as the page does
            SoundTriggersTest.run();
            AccuracyTest.run();
            ImageWarningsTest.run();
            AlertsTest.run();
            pixelstudios.catalog.WarningListTest.run();
            pixelstudios.catalog.PageMenusTest.run();   // (2027-01-02) the Filters, Sort and Contents menus' list: whole, and its code matches
            pixelstudios.catalog.MenuGuidesTest.run();   // (2027-01-02) the Guides menu's list: whole, each page has its address, each heading is in the guide (with and without its add-on); the menus' shared reader in node
            pixelstudios.catalog.CardFoldersTest.run();   // (2027-01-02) the card libraries' built-in folders: one list for the page and the server
            pixelstudios.catalog.MenusTest.run();   // (2027-01-02) the Catalog's and the Workshop's menus: whole, and their code by id matches
            pixelstudios.videos.DraggingScenesTest.run();   // (2027-01-02) a scene's beats, and the Dragging scene alert's sums and trim   // (2027-01-01) the warnings' list: whole, its rules, its words, code and list match
            ProjectValidatorsTest.run();
            ProgressReportValidatorTest.run();
            AudioMixTest.run();
            BuildSignatureTest.run();
            FileServingTest.run();
            ModelRunnerTest.run();
            ModelRolesTest.run();   // (2027-01-02) the locally hosted models' role names and pictures: one list, matching ModelRole
            OfferedModelsTest.run();   // (2027-01-02) a message that names a model takes the names from the models that come with the app
            ImageToolTest.run(ctx.tmp());
            NetTest.run();
            LogTest.run();
            LazyTest.run();
            InsideTest.run();
            ComputerTest.run();
            FilterPathTest.run();
            DownloadAddressTest.run();
            SlowToolsTest.run();
            WordSearchTest.run();
            RoutesTest.run();
            JsonStreamTest.run();
            LipSyncTest.run();
            WordTimingTest.run();
            SmallEchoTest.run();
            MacTurnTest.run();   // (2026-12-29) the one turn on this Mac
            CutoutCleanTest.run();   // (2026-12-29) a cut-out's clean-up
            ChangedItemsTest.run();   // (2026-12-29) the search's to-do list
            IndexStoreTest.run();   // (2026-12-29) the semantic index in split files
            MemberMomentsTest.run();
            TimeMarksTest.run();   // (2026-12-30) a scene's named marks and a sound's rhythm
        SceneScriptTest.run();
            AutopilotUnitTests.run();
            CoverTemplatesTest.run();
            CoverValidatorsTest.run();
            ShapeLibraryTest.run();
            StudioPacksTest.run();
            DevTestStudioTest.run();
            FilmDaoTest.run();
            FilmServicesTest.run();
            FilmValidationTest.run();
            FilmExportEqualiserTest.run();
            ModelServiceTest.run();
            ModelValidatorTest.run();
            Lists3dTest.run();
            InstagramUnitTest.run();
            PublishingServicesTest.run();
            PublishingValidatorsTest.run();
            YouTubeUnitTest.run();
            VoiceStudioDaoTest.run();
            VoiceStudioServicesTest.run();
            VoiceStudioValidatorsTest.run();
            MusicBedBeatTest.run();
            ReadyMadesTest.run();
            AudioBridgeBeatsTest.run();
            AudioBridgeCutsTest.run();
            WatermarkServicesTest.run();
            WatermarkValidatorTest.run();
        } finally {
            Config.useData(before);
            Config.useApp(appBefore);
        }
    }
}
