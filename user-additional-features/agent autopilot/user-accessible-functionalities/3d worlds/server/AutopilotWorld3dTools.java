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
        new AutopilotTools.Tool("list_3d_world_options", "props3d", "What the World maker can make: every choice of a smooth 3D world (land, water, main building, time of day, weather, wind, waves, ground, camera, shape, size, what is scattered about) and the camera flights. Read it before make_3d_world; words must be exactly as listed.", AutopilotTools.schema()),
        new AutopilotTools.Tool("make_3d_world", "props3d", "Make a smooth 3D world (a land, drawn from one camera angle) and save it as a picture in Catalog → Images, to use as a background; make_blocky_world makes one of blocks. world: {biome, water, centre (the main building), time, weather, wind (none, gentle, strong: trees, grass and flowers bend in a flight or a 3D scene), waves (still, gentle, stormy: the water rolls and boats ride it), ground (smooth, bumpy, rocky), plants (simple, branching: trees that branch, with a meadow of grass and flowers), water_look (plain, clear: see-through, slower to render), underwater (none, soft, bright: light patterns moving under the water), surface ({made: paper, card, felt, wood…, worn, dirty, glow 0-1}), view (camera), shape (vertical 9:16, wide 16:9 or square), size (32, 40 or 56), seed (a whole number: the same recipe and seed give the same land), trees 0-1, hills 0-1, path true|false, clouds true|false, scatter {kind: 0-3 (none, a few, some, lots)}, models (your own 3D things standing in it, 3D words too: [{image, x (right), z (toward the camera), up (blocks above the ground), scale, turn 0-3, walk, made (paper|card|felt)}])}; every word as list_3d_world_options gives it, anything left out takes its default. The picture keeps the world's recipe, so it opens as a real 3D place in the studio (Walk around it). flight (optional) also records a camera flight through it as a video for a scene's background (Catalog → Videos): {move, seconds 3-20}; it takes about as long as the flight. Then wait_for_page_jobs for its picture id (and video id) and look at it. Its tags must start with place.",
            AutopilotTools.schema("name", "string", "Its name (≤ 80)", true, "world", "object", "The world's choices; pictures puts the owner's own pictures on its walls and ground", true, "flight", "object", "A camera flight to record as a video: {move, seconds}", false,
                "description", "string", "What it shows, 20–2,000 characters", true, "tags", "array", "2–12 tags: place first, then what it is", true, "aliases", "array", "Other names", false)));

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
