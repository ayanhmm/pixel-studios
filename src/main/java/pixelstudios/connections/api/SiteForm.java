package pixelstudios.connections.api;

import pixelstudios.util.Keys;
import pixelstudios.util.U;
import java.util.List;
import java.util.Map;

/** A site as it is sent to be added or changed (POST /api/sites). Texts are trimmed; what wasn't sent is empty. */
public record SiteForm(String sentId, String name, String url, String note, String plan, List<?> domains, String kind, String type,
                       boolean mediaSent, Object media, String test) {
    public static SiteForm of(Map<String, Object> body) {
        return new SiteForm(U.truthy(body, Keys.ID) ? U.str(body, Keys.ID) : "", U.str(body, Keys.NAME).strip(), U.str(body, Keys.URL).strip(),
                U.str(body, Keys.NOTE).strip(), U.truthy(body, Keys.PLAN) ? U.str(body, Keys.PLAN) : "free + paid", U.splitDomains(U.str(body, Keys.DOMAINS)),
                U.str(body, Keys.KIND), "api".equals(U.str(body, Keys.TYPE)) ? "api" : "website",
                body.containsKey(Keys.MEDIA), body.get(Keys.MEDIA), U.str(body, Keys.TEST).strip());
    }

    /** Whether this adds a site (no id was sent). */
    public boolean isNew() { return sentId.isEmpty(); }

    /** Its id: the one sent, or one made from its name. */
    public String id() { return isNew() ? U.slug(name, "item") : sentId; }
}
