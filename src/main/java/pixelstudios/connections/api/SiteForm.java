package pixelstudios.connections.api;

import pixelstudios.util.U;
import java.util.List;
import java.util.Map;

/** A site as it is sent to be added or changed (POST /api/sites). Texts are trimmed; what wasn't sent is empty. */
public record SiteForm(String sentId, String name, String url, String note, String plan, List<?> domains, String kind, String type,
                       boolean mediaSent, Object media, String test) {
    public static SiteForm of(Map<String, Object> body) {
        return new SiteForm(U.truthy(body, "id") ? U.str(body, "id") : "", U.str(body, "name").strip(), U.str(body, "url").strip(),
                U.str(body, "note").strip(), U.truthy(body, "plan") ? U.str(body, "plan") : "free + paid", U.splitDomains(U.str(body, "domains")),
                U.str(body, "kind"), "api".equals(U.str(body, "type")) ? "api" : "website",
                body.containsKey("media"), body.get("media"), U.str(body, "test").strip());
    }

    /** Whether this adds a site (no id was sent). */
    public boolean isNew() { return sentId.isEmpty(); }

    /** Its id: the one sent, or one made from its name. */
    public String id() { return isNew() ? U.slug(name, "item") : sentId; }
}
