package testsupport.runner;

import testsupport.helpers.Group;

import java.util.LinkedHashMap;
import java.util.Map;

/** Every area's groups, by name. */
final class Registry {
    private Registry() {}

    static Map<String, Group> all() {
        Map<String, Group> g = new LinkedHashMap<>();
        pixelstudios.web.addons.AddonsGroups.register(g);
        addontests.autopilot.AutopilotGroups.register(g);
        addontests.filmeditor.FilmEditorGroups.register(g);
        addontests.player3d.Player3dGroups.register(g);
        addontests.voicestudio.VoiceStudioGroups.register(g);
        addontests.covermaker.CoverMakerGroups.register(g);
        addontests.semanticsearch.SemanticSearchGroups.register(g);
        addontests.motioneffects.MotionEffectsGroups.register(g);
        addontests.videostyles.VideoStylesGroups.register(g);
        addontests.explainerblocks.ExplainerBlocksGroups.register(g);
        addontests.audiobridge.AudioBridgeGroups.register(g);
        pixelstudios.web.backup.BackupGroups.register(g);
        pixelstudios.web.basics.BasicsGroups.register(g);
        pixelstudios.web.builds.BuildsGroups.register(g);
        pixelstudios.web.catalog.CatalogGroups.register(g);
        pixelstudios.web.connections.ConnectionsGroups.register(g);
        pixelstudios.web.imports.ImportsGroups.register(g);
        pixelstudios.web.instructions.InstructionsGroups.register(g);
        pixelstudios.web.projects.ProjectsGroups.register(g);
        pixelstudios.web.publishing.PublishingGroups.register(g);
        pixelstudios.web.scenes.ScenesGroups.register(g);
        pixelstudios.web.templates.TemplatesGroups.register(g);
        pixelstudios.web.videos.VideosGroups.register(g);
        pixelstudios.web.voices.VoicesGroups.register(g);
        testsupport.unit.UnitGroups.register(g);
        return g;
    }
}
