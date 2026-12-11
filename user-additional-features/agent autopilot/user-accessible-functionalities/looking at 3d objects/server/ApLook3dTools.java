package pixelstudios.addons.autopilot.looking3d;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.tools.ApCtx;
import pixelstudios.addons.autopilot.tools.ApTools;
import pixelstudios.util.Keys;
import pixelstudios.addons.AddOns;
import pixelstudios.ai.LocalModels;
import pixelstudios.store.Store;
import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Auto-pilot: looking at 3D objects (2026-12-10). One of Auto-pilot's groups of tools, in a folder of its own. It runs the
 * 3D player's tools/look.mjs (headless Chrome; reads only), shows the picture in the chat and asks a model that sees.
 */
public final class ApLook3dTools implements AddOns.Server, ApTools.Part {
    static final List<ApTools.Tool> TOOLS = List.of(
        new ApTools.Tool("look_at_3d_object", "look3d", "Look at a 3D prop or character from several sides before using it in a scene. views: comma-separated front, right, left, back, top, bottom, three-quarter, or H:V degrees (up to 12; default front,right,back,top). The picture is shown in the chat and described by a model that can see. Changes nothing.",
            ApTools.schema("image_id", "string", "The 3D object's picture id (img-…)", true, "question", "string", "What to check", true, "views", "string", "The views", false)));
    @Override public List<ApTools.Tool> tools() { return TOOLS; }
    @Override public String summary(String name, Map<String, Object> a) { return name.equals("look_at_3d_object") ? "Looked at the 3D object " + U.str(a, Keys.IMAGE_ID) : null; }

    @Override public ApTools.Out run(ApCtx ctx, String name, Map<String, Object> a) throws IOException {
        if (!name.equals("look_at_3d_object")) return ApTools.Out.err("No tool " + name);
        String id = U.str(a, Keys.IMAGE_ID), views = U.str(a, Keys.VIEWS).isBlank() ? "front,right,back,top" : U.str(a, Keys.VIEWS).replace(" ", "");
        String what;
        synchronized (Store.LOCK) {
            Map<String, Object> im = Store.IMAGES.get(id);
            if (im == null || U.str(im, Keys.MODEL).isBlank()) return ApTools.Out.err(id + " isn't a 3D object. search_catalog finds them.");
            what = U.str(im, Keys.NAME);
        }
        if (!views.matches("[a-z0-9:,.-]{1,200}") || views.split(",").length > 12) return ApTools.Out.err("views: up to 12 of front, right, left, back, top, bottom, three-quarter or H:V.");
        Path player = AddOns.folder("3d-player"), script = player == null ? null : player.resolve("tools").resolve("look.mjs");
        if (script == null || !Files.isRegularFile(script)) return ApTools.Out.err("The 3D player add-on isn't installed. Contact the app administrator to get it.");
        String node = null;
        for (String n : List.of("/opt/homebrew/bin/node", "/usr/local/bin/node", "/usr/bin/node")) if (node == null && Files.isExecutable(Path.of(n))) node = n;
        if (node == null) return ApTools.Out.err("Looking at 3D objects needs Node 22 or newer, which isn't installed.");
        Files.createDirectories(LocalModels.testsDir());
        Path png = LocalModels.testsDir().resolve("ap-look-" + U.hex(4) + ".png"), log = Files.createTempFile("ap-look3d-", ".txt");
        try {
            ProcessBuilder pb = new ProcessBuilder(node, script.toString(), id, views, png.toString()).redirectErrorStream(true).redirectOutput(log.toFile());
            pb.environment().put(AutopilotKeys.PIXEL_STUDIOS_PORT, String.valueOf(Config.port()));
            Process pr = pb.start();
            if (!pr.waitFor(100, TimeUnit.SECONDS)) { pr.destroyForcibly(); return ApTools.Out.err("It took too long to draw."); }
            if (pr.exitValue() != 0 || !Files.isRegularFile(png)) return ApTools.Out.err("It couldn't be drawn: " + U.cut(Files.readString(log).strip(), 300));
            ctx.picture("/user-data/" + Config.ud().normalize().relativize(png.normalize()), what + " (" + views + ")");
            if (Files.size(png) > 4_500_000) return ApTools.Out.err("The picture is too big to send to a model; ask for fewer views.");
            return ctx.look(U.obj(Keys.MIME, "image/png", AutopilotKeys.B64, Base64.getEncoder().encodeToString(Files.readAllBytes(png))),
                    "A 3D object (" + what + ") seen from these sides, one labelled panel each: " + views + ". " + U.str(a, AutopilotKeys.QUESTION));
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); return ApTools.Out.err("Stopped."); }
        finally { Files.deleteIfExists(log); }
    }
}
