package pixelstudios.addons.player3d.service;

import pixelstudios.util.ProgramFinder;
import pixelstudios.addons.AddOns;
import pixelstudios.addons.player3d.api.LookService;
import pixelstudios.ai.Models;
import pixelstudios.config.Config;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Looking at a 3D object (2026-12-15; Auto-pilot did this itself until add-ons were made independent): runs this add-on's
 * tools/look.mjs (Node, and headless Chrome; reads only) and keeps the picture in the tests folder of the local models.
 */
public final class LookServiceImpl implements LookService {
    @Override public Response look(Map<String, Object> body) throws IOException {
        String id = Util.str(body, Keys.IMAGE_ID), views = Util.str(body, Keys.VIEWS).isBlank() ? "front,right,back,top" : Util.str(body, Keys.VIEWS).replace(" ", "");
        synchronized (Store.LOCK) {
            Map<String, Object> im = Store.IMAGES.get(id);
            if (im == null || Util.str(im, Keys.MODEL).isBlank()) return Response.err(404, id + " isn't a 3D object.");
        }
        if (!views.matches("[a-z0-9:,.-]{1,200}") || views.split(",").length > 12) return Response.err(400, "views: up to 12 of front, right, left, back, top, bottom, three-quarter, H:V or H:V:L.");
        Path script = AddOns.folder("3d-player").resolve("tools").resolve("look.mjs");
        if (!Files.isRegularFile(script)) return Response.err(404, "tools/look.mjs is missing.");
        Path node = ProgramFinder.find("node");
        if (node == null) return Response.err(400, "Looking at 3D objects needs Node 22 or newer, which isn't installed.");
        Files.createDirectories(Models.tests());
        Path png = Models.tests().resolve("ap-look-" + Util.hex(4) + ".png"), log = Files.createTempFile("look3d-", ".txt");
        try {
            ProcessBuilder pb = new ProcessBuilder(node.toString(), script.toString(), id, views, png.toString()).redirectErrorStream(true).redirectOutput(log.toFile());
            pb.environment().put("PIXEL_STUDIOS_PORT", String.valueOf(Config.port()));
            pb.environment().put("PIXEL_STUDIOS_CHROME", ProgramFinder.chrome().toString());
            Process pr = pb.start();
            if (!pr.waitFor(100, TimeUnit.SECONDS)) { pr.destroyForcibly(); return Response.err(504, "It took too long to draw."); }
            if (pr.exitValue() != 0 || !Files.isRegularFile(png)) return Response.err(500, "It couldn't be drawn: " + Util.cut(Files.readString(log).strip(), 300));
            return Response.ok(Util.obj(Keys.FILE, Config.ud().normalize().relativize(png.normalize()).toString().replace('\\', '/'), Keys.VIEWS, views));
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); return Response.err(500, "Stopped."); }
        finally { Files.deleteIfExists(log); }
    }
}
