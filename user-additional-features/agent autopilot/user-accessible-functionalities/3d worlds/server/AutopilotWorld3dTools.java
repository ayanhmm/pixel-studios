package pixelstudios.addons.autopilot.worlds3d;

import pixelstudios.addons.autopilot.tools.AutopilotContext;
import pixelstudios.addons.autopilot.tools.AutopilotRouteTools;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.addons.autopilot.tools.PageJobKind;
import pixelstudios.addons.autopilot.tools.WorldChoices;
import pixelstudios.addons.AddOns;
import pixelstudios.config.AddOnFolders;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot: 3D worlds (2026-12-26): the smooth lands of the World maker (Basic art). One of Auto-pilot's folders of tools, in the group "3D props, worlds
 * and movements". What can be made is that add-on's own catalog (catalog/world-catalog.json, checked against the page by a page check); the checks
 * are the blocky worlds' too (tools.WorldChoices). Making a world is a page job: the page draws it.
 */
public final class AutopilotWorld3dTools implements AddOns.Server, AutopilotTools.Part {
    static final String CATALOG = "3d player/user-accessible-features/basic world/catalog/world-catalog.json";

    static final List<AutopilotTools.Tool> TOOLS = List.of(
        AutopilotTools.tool("list_3d_world_options", "props3d", AutopilotTools.schema()),
        AutopilotTools.tool("make_3d_world", "props3d",
            AutopilotTools.schema("name", "string", true, "world", "object", true, "flight", "object", false,
                "description", "string", true, "tags", "array", true, "aliases", "array", false)));

    @Override public List<AutopilotTools.Tool> tools() { return TOOLS; }
    @Override public String needs() { return "basic-world"; }

    @Override public String summary(String name, Map<String, Object> a) {
        return name.equals("make_3d_world") ? "Asked to make the 3D world " + Util.cut(Util.str(a, Keys.NAME), 60) : "Read what the World maker can make";
    }

    @Override public AutopilotTools.Out run(AutopilotContext ctx, String name, Map<String, Object> a) throws IOException {
        Path p = AddOnFolders.dir().resolve(CATALOG);
        if (!Files.isRegularFile(p)) return AutopilotTools.Out.err("The World maker add-on isn't installed. Contact the app administrator to get it.");
        Map<String, Object> cat = Util.map(Json.parse(Files.readString(p)));
        if (name.equals("list_3d_world_options")) return AutopilotTools.Out.ok(AutopilotTools.part("3D world choices (make_3d_world world: key → word):\n" + WorldChoices.listing(cat), a));
        String nm = Util.str(a, Keys.NAME).strip();
        if (nm.isEmpty() || nm.length() > 80) return AutopilotTools.Out.err("Give it a name of at most 80 characters.");
        String bad = AutopilotRouteTools.detailsProblem(name, a);
        if (bad == null) bad = WorldChoices.problem(cat, a);
        return bad != null ? AutopilotTools.Out.err(bad) : PageJobKind.ask("world3d", nm, WorldChoices.spec(a), a);
    }
}
