package pixelstudios.addons.autopilot.picturecards;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.tools.AutopilotContext;
import pixelstudios.addons.autopilot.tools.AutopilotStudioSearch;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot: pictures and cards (2026-12-09, owner: "all functionalities that the website provides, the agent should have option to access them").
 * One of Auto-pilot's groups of tools, in a folder of its own under the agent autopilot add-on's
 * user-accessible-functionalities/; each tool is one studio route, called as the page calls it (AutopilotTools.RoutePart).
 * Without this folder the group has no tools, and Auto-pilot's Permissions tab says to contact the app administrator.
 */
public final class AutopilotImageTools extends AutopilotTools.RoutePart {
    static final List<AutopilotTools.RouteTool> ROUTES = List.of(
        AutopilotTools.rt("change_picture", "images", "POST", "images/{image_id}", "image", "image_id", "string", true, "fields", "object", true),
        AutopilotTools.rt("remove_background", "images", "POST", "images/{image_id}/cutout", "image", "image_id", "string", true,
            "clean", "boolean", false),
        // (2026-12-29) a cut-out cleaned up afterwards, at another strength, or put back as it was
        AutopilotTools.rt("clean_cutout", "images", "POST", "images/{image_id}/cutout/clean", "image",
            "image_id", "string", true, "variant", "string", true, "strength", "number", false, "undo", "boolean", false),
        AutopilotTools.rt("search_open_pictures", "images", "GET", "openverse/images/search?q,page", null, "q", "string", true, "page", "string", false),
        AutopilotTools.rt("save_open_picture", "images", "POST", "openverse/images/save", "image", "id", "string", true, "fields", "object", false),
        AutopilotTools.rt("search_commons", "images", "GET", "commons/search?q", null, "q", "string", true),
        AutopilotTools.rt("save_commons_picture", "images", "POST", "commons/save", "image", "fields", "object", true),
        AutopilotTools.rt("search_nasa", "images", "GET", "nasa/{medium}/search?q,page", null, "medium", "string", true, "q", "string", true, "page", "string", false),
        AutopilotTools.rt("save_nasa", "images", "POST", "nasa/{medium}/save", null, "medium", "string", true, "id", "string", true, "fields", "object", false),
        AutopilotTools.rt("set_video_card", "images", "POST", "reels/{video_id}/images", "video", "video_id", "string", true, "image_id", "string", false, "variant", "string", false, "fields", "object", false),
        AutopilotTools.rt("set_project_card", "images", "POST", "projects/{project_id}/images", "project", "project_id", "string", true, "image_id", "string", false, "variant", "string", false, "fields", "object", false),
        AutopilotTools.rt("card_from_picture", "images", "POST", "reels/{video_id}/images/{card_id}/image?from_image,variant", "video", "video_id", "string", true, "card_id", "string", true, "from_image", "string", true, "variant", "string", false),
        AutopilotTools.rt("project_card_from_picture", "images", "POST", "projects/{project_id}/images/{card_id}/image?from_image,variant", "project", "project_id", "string", true, "card_id", "string", true, "from_image", "string", true, "variant", "string", false),
        AutopilotTools.rt("set_video_video_card", "images", "POST", "reels/{video_id}/videos", "video", "video_id", "string", true, "fields", "object", true),
        AutopilotTools.rt("set_project_video_card", "images", "POST", "projects/{project_id}/videos", "project", "project_id", "string", true, "fields", "object", true),
        AutopilotTools.rt("generate_video_card", "images", "POST", "reels/{video_id}/videos/{card_id}/generate", "video", "video_id", "string", true, "card_id", "string", true),
        AutopilotTools.rt("change_catalog_video", "images", "POST", "videos/{catalog_video_id}", "catalog video", "catalog_video_id", "string", true, "fields", "object", true),
        AutopilotTools.rt("generate_card", "images", "POST", "reels/{video_id}/images/{card_id}/generate", "video", "video_id", "string", true, "card_id", "string", true));
    @Override public List<AutopilotTools.RouteTool> routes() { return ROUTES; }

    @Override public AutopilotTools.Out run(AutopilotContext ctx, String name, Map<String, Object> a) throws IOException {
        if (name.equals("set_video_card") || name.equals("set_project_card")) {
            String no = oneCall(a);
            if (no != null) return AutopilotTools.Out.err(no);
        }
        return super.run(ctx, name, a);
    }

    /**
     * (2026-12-17, owner: found picture to card in one call, no empty cards) image_id (or from_image) and variant given beside
     * fields go into the card as from_image and variant, so one call makes the card from a Catalog picture. A new card
     * (no id) with no picture and no Generate settings isn't made: it would be an empty box in the video. The answer then
     * names close Catalog pictures, when the search finds any.
     */
    static String oneCall(Map<String, Object> a) throws IOException {
        Map<String, Object> fields = new LinkedHashMap<>(Util.map(a.get(AutopilotKeys.FIELDS)));
        for (String k : List.of(Keys.IMAGE_ID, Keys.FROM_IMAGE)) {
            String v = Util.str(a, k).strip();
            a.remove(k);
            if (!v.isEmpty() && Util.str(fields, Keys.FROM_IMAGE).isBlank()) fields.put(Keys.FROM_IMAGE, v);
        }
        if (!Util.str(a, Keys.VARIANT).isBlank()) { if (Util.str(fields, Keys.VARIANT).isBlank()) fields.put(Keys.VARIANT, Util.str(a, Keys.VARIANT).strip()); a.remove(Keys.VARIANT); }
        a.put(AutopilotKeys.FIELDS, fields);
        boolean isNew = Util.str(fields, Keys.ID).isBlank();
        boolean picture = !Util.str(fields, Keys.FROM_IMAGE).isBlank() || !Util.str(fields, Keys.LIBRARY).isBlank() || !Util.str(fields, Keys.FILE).isBlank();
        boolean gen = !Util.map(fields.get(Keys.GEN)).isEmpty() && !Util.str(Util.map(fields.get(Keys.GEN)), Keys.PROMPT).isBlank();
        if (!isNew || picture || gen) return null;
        String about = (Util.str(fields, Keys.NAME) + " " + Util.str(fields, Keys.NOTES)).strip();
        String close = about.isEmpty() ? "" : AutopilotStudioSearch.find(about, "images", 3);
        boolean found = close.contains("- [");
        return "No card made: a new card needs a picture or Generate settings, or it shows as an empty box in the video. "
                + "Give image_id (a Catalog picture), or fields.gen {prompt, via} to generate one."
                + (found ? " Close Catalog pictures for “" + Util.cut(about, 60) + "”:\n" + close : "");
    }
}
