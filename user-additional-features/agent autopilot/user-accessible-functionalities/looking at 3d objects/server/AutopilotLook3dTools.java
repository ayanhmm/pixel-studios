package pixelstudios.addons.autopilot.looking3d;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.tools.AutopilotContext;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.util.Keys;
import pixelstudios.addons.AddOns;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.config.Config;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot: looking at 3D objects (2026-12-10). One of Auto-pilot's groups of tools, in a folder of its own. It asks the 3D
 * player's route {@code POST /api/3d-player/look} for the picture (headless Chrome; reads only), shows it in the chat and
 * asks a model that sees.
 */
public final class AutopilotLook3dTools implements AddOns.Server, AutopilotTools.Part {
    static final List<AutopilotTools.Tool> TOOLS = List.of(
        new AutopilotTools.Tool("look_at_3d_object", "look3d", "Look at a 3D prop or character from several sides before using it in a scene. views: comma-separated front, right, left, back, top, bottom, three-quarter, or H:V or H:V:L degrees (H turns it, V sees it from above, L leans it over; up to 12; default front,right,back,top). The picture is shown in the chat and described by a model that can see. Changes nothing.",
            AutopilotTools.schema("image_id", "string", "The 3D object's picture id (img-…)", true, "question", "string", "What to check", true, "views", "string", "The views", false)));
    @Override public List<AutopilotTools.Tool> tools() { return TOOLS; }
    @Override public String summary(String name, Map<String, Object> a) { return name.equals("look_at_3d_object") ? "Looked at the 3D object " + Util.str(a, Keys.IMAGE_ID) : null; }

    @Override public AutopilotTools.Out run(AutopilotContext ctx, String name, Map<String, Object> a) throws IOException {
        if (!name.equals("look_at_3d_object")) return AutopilotTools.Out.err("No tool " + name);
        String id = Util.str(a, Keys.IMAGE_ID), what;
        synchronized (Store.LOCK) {
            Map<String, Object> im = Store.IMAGES.get(id);
            if (im == null || Util.str(im, Keys.MODEL).isBlank()) return AutopilotTools.Out.err(id + " isn't a 3D object. search_catalog finds them.");
            what = Util.str(im, Keys.NAME);
        }
        // (2026-12-15) the 3D player draws it, behind its own route: this folder names no file of that add-on; without it the studio finds no route
        Response r = AutopilotTools.api("POST", Util.obj(Keys.IMAGE_ID, id, Keys.VIEWS, Util.str(a, Keys.VIEWS)), "3d-player", "look");
        if (r.status() != 200) return AutopilotTools.Out.err(AutopilotTools.bad(r));
        String views = Util.str(Util.map(r.body()), Keys.VIEWS);
        Path png = Config.ud().resolve(Util.str(Util.map(r.body()), Keys.FILE)).normalize();
        if (!png.startsWith(Config.ud().normalize()) || !Files.isRegularFile(png)) return AutopilotTools.Out.err("The picture is missing.");
        ctx.picture("/user-data/" + Config.ud().normalize().relativize(png).toString().replace('\\', '/'), what + " (" + views + ")");
        if (Files.size(png) > 4_500_000) return AutopilotTools.Out.err("The picture is too big to send to a model; ask for fewer views.");
        return ctx.look(Util.obj(Keys.MIME, "image/png", AutopilotKeys.B64, Base64.getEncoder().encodeToString(Files.readAllBytes(png))),
                "A 3D object (" + what + ") seen from these sides, one labelled panel each: " + views + ". " + Util.str(a, AutopilotKeys.QUESTION));
    }
}
