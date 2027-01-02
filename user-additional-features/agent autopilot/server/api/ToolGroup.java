package pixelstudios.addons.autopilot.api;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One permission group of Auto-pilot's tools. Every group Auto-pilot knows is in {@link #ALL}, in the Permissions tab's
 * order: id → its default (allowed, ask or never). (2027-01-02) Its name and what it lets Auto-pilot do are words, in the agent
 * autopilot add-on's resources/configs/autopilot/words.json ("groups", by id: dao.AutopilotWords); every permission stays here.
 * The owner: create and edit freely, ask before building and deleting; publishing, drawing and settings never.
 */
public record ToolGroup(String id, String mode) {
    public static final List<ToolGroup> ALL = List.of(
        new ToolGroup("reading", "allowed"),
        new ToolGroup("guides", "allowed"),
        new ToolGroup("pictures", "allowed"),
        new ToolGroup("drafting", "allowed"),
        new ToolGroup("creating", "allowed"),
        new ToolGroup("scenes", "allowed"),
        new ToolGroup("images", "allowed"),
        new ToolGroup("drawing", "allowed"),
        new ToolGroup("templates", "allowed"),
        new ToolGroup("movements", "allowed"),
        new ToolGroup("voices", "allowed"),
        new ToolGroup("sounds", "allowed"),
        new ToolGroup("film", "allowed"),
        new ToolGroup("watermarks", "allowed"),
        new ToolGroup("characters3d", "allowed"),
        new ToolGroup("blocky", "allowed"),
        new ToolGroup("props3d", "allowed"),
        new ToolGroup("look3d", "allowed"),
        new ToolGroup("reviews", "allowed"),
        new ToolGroup("ideas", "allowed"),
        new ToolGroup("workflows", "allowed"),
        new ToolGroup("debugging", "allowed"),
        new ToolGroup("issues", "allowed"),
        new ToolGroup("testing", "allowed"),
        new ToolGroup("building", "ask"),
        new ToolGroup("localmodels", "ask"),
        new ToolGroup("instructions", "ask"),
        new ToolGroup("packs", "ask"),
        new ToolGroup("deleting", "ask"),
        new ToolGroup("publishing", "never"),
        new ToolGroup("settings", "never"));
    /** Each group's id → its default mode (allowed, ask or never). */
    public static final Map<String, String> DEFAULTS = Collections.unmodifiableMap(defaults());

    private static Map<String, String> defaults() {
        Map<String, String> out = new LinkedHashMap<>();
        for (ToolGroup g : ALL) out.put(g.id(), g.mode());
        return out;
    }
}
