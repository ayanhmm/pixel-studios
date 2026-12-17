package pixelstudios.addons.covermaker;

import pixelstudios.addons.covermaker.api.CoverTemplateService;
import pixelstudios.addons.covermaker.dao.CoverTemplateDao;
import pixelstudios.addons.covermaker.service.CoverTemplateServiceImpl;
import pixelstudios.addons.covermaker.service.VideoCoverDocument;
import pixelstudios.addons.covermaker.validation.CoverValidator;
import pixelstudios.addons.covermaker.web.CoverTemplateRoutes;
import pixelstudios.addons.AddOns;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * The cover maker add-on (2026-12-09, owner: "cover maker: built from the video's own frames, characters and title, using
 * the template system"). The page draws a cover (a YouTube thumbnail, 1280×720) from a cover template: where the
 * background (a frame of the video or a scene's place), up to three of the video's characters and the title go, and how
 * the title looks. It saves the result as the video's thumbnail through the studio's own route (reels/&lt;id&gt;/thumbnail/upload),
 * so undo brings the old one back.
 *
 * <p>Cover templates are built in (here) or your own: cover-maker/templates/&lt;id&gt;.json in the studio's user-data (on its
 * own, its start.sh: this folder's user-data/). GET /cover-maker/templates; POST /cover-maker/templates {id?, from?, name,
 * layout}; DELETE /cover-maker/templates/&lt;id&gt; (into Recently deleted).
 *
 * <p>(2026-12-09, owner: sizes, drag and drop, "make sure these settings are also present in import/export/duplicate…") A
 * video keeps its cover design as its own field {@code cover} (see {@code validation.CoverValidator}): what the cover maker opens with,
 * copied wherever the video goes. The studio asks the add-ons about a field it doesn't know (AddOns.videoFieldError).
 */
public final class CoverMakerAddOn implements AddOns.Server {
    private final CoverTemplateService templates = new CoverTemplateServiceImpl();
    private final CoverTemplateRoutes routes = new CoverTemplateRoutes(templates);

    public CoverMakerAddOn() {}

    @Override public void start() { templates.load(); }

    @Override public Response route(Request q) { return routes.route(q); }

    @Override public String videoFieldError(String field, Object v) { return CoverValidator.fieldError(field, v); }
    @Override public java.util.Set<String> videoFields() { return java.util.Set.of("cover", "covers"); }
    @Override public List<Path> backupDirs() { return List.of(CoverTemplateDao.dir()); }

    @Override public Object videoFieldOut(String field, Object v, Map<String, Object> reel) { return VideoCoverDocument.out(field, v, reel); }
    @Override public Object videoFieldIn(String field, Object v, Map<String, Object> reel, List<String> sceneIds, boolean checking, List<String> problems) {
        return VideoCoverDocument.in(field, v, reel, sceneIds, checking, problems);
    }
}
