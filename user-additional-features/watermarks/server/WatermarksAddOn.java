package pixelstudios.addons.watermarks;

import pixelstudios.addons.watermarks.api.WatermarkFolderService;
import pixelstudios.addons.watermarks.api.WatermarkService;
import pixelstudios.addons.watermarks.service.Stamp;
import pixelstudios.addons.watermarks.service.WatermarkFolderServiceImpl;
import pixelstudios.addons.watermarks.service.WatermarkServiceImpl;
import pixelstudios.addons.watermarks.web.WatermarkRoutes;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.addons.AddOns;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * The watermarks add-on: the owner's own watermarks (a picture, or a line of text such as "@pixel.studios"), made once in
 * Resources → Branding → Watermarks and stamped on at Build ({@link Stamp}). The studio keeps the saved files and the
 * settings that name them ({@link Brand}).
 */
public final class WatermarksAddOn implements AddOns.Server, AddOns.Watermarks {
    private final WatermarkService marks = new WatermarkServiceImpl();
    private final WatermarkFolderService folders = new WatermarkFolderServiceImpl();
    private final WatermarkRoutes routes = new WatermarkRoutes(marks, folders);

    public WatermarksAddOn() {}

    @Override public Response route(Request q) throws IOException { return routes.route(q); }

    @Override public String filter(List<Map<String, Object>> items, int[] wh, String in, String out, List<String> inputs, int next, List<Path> temp) throws IOException {
        return Stamp.filter(items, wh, in, out, inputs, next, temp);
    }

    // ------------------------------------------------------------ folders
    @Override public List<String> folders() { return folders.folders(); }

    @Override public void attachPicture(Map<String, Object> w, Path src) throws IOException { marks.attachPicture(w, src); }
}
