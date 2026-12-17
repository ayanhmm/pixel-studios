package pixelstudios.connections.api;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

/** A site as it is sent to be added or changed (POST /api/sites). Texts are trimmed; what wasn't sent is empty. */
public record SiteForm(String sentId, String name, String url, String note, String plan, List<?> domains, String kind, String type,
                       boolean mediaSent, Object media, String test) {
    public static SiteForm of(Map<String, Object> body) {
        return new SiteForm(Util.truthy(body, Keys.ID) ? Util.str(body, Keys.ID) : "", Util.str(body, Keys.NAME).strip(), Util.str(body, Keys.URL).strip(),
                Util.str(body, Keys.NOTE).strip(), Util.truthy(body, Keys.PLAN) ? Util.str(body, Keys.PLAN) : "free + paid", Util.splitDomains(Util.str(body, Keys.DOMAINS)),
                Util.str(body, Keys.KIND), "api".equals(Util.str(body, Keys.TYPE)) ? "api" : "website",
                body.containsKey(Keys.MEDIA), body.get(Keys.MEDIA), Util.str(body, Keys.TEST).strip());
    }

    /** Whether this adds a site (no id was sent). */
    public boolean isNew() { return sentId.isEmpty(); }

    /** Its id: the one sent, or one made from its name. */
    public String id() { return isNew() ? Util.slug(name, "item") : sentId; }
}
