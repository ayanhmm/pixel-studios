package pixelstudios.connections.api;

import pixelstudios.http.Response;
import java.util.Map;

/** The user's own sites (built-in ones are config files), and where any site puts its watermark. */
public interface SiteService {
    /** Adds or changes one of the user's own sites. */
    Response save(Map<String, Object> body);

    /** Where a site puts its watermark: {areas: [{label, x, y, w, h}]} in % of the picture, or {reset: true}. */
    Response saveWatermarks(String sid, Map<String, Object> body);

    /** Removes one of the user's own sites. */
    Response remove(String sid);
}
