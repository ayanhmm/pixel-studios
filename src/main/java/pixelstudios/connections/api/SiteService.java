package pixelstudios.connections.api;

import pixelstudios.http.Resp;
import java.util.Map;

/** The user's own sites (built-in ones live in settings.txt), and where any site puts its watermark. */
public interface SiteService {
    /** Adds or changes one of the user's own sites. */
    Resp save(Map<String, Object> body);

    /** Where a site puts its watermark: {areas: [{label, x, y, w, h}]} in % of the picture, or {reset: true}. */
    Resp saveWatermarks(String sid, Map<String, Object> body);

    /** Removes one of the user's own sites. */
    Resp remove(String sid);
}
