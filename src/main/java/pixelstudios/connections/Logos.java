package pixelstudios.connections;

import pixelstudios.addons.AddOns;
import pixelstudios.config.Config;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;

import java.nio.file.Files;
import java.util.Map;

/**
 * (2027-01-02, the owner: "One shared server function finds the picture, in this order: his own icon, the add-on's logos/,
 * static/graphics/company-logos/, static/graphics/site-logos/, then today's fallback") Where a Connections entry's picture is.
 * A built-in connection names its logo in its config ("logo": a short name, the file's name without .png); one the owner added
 * himself needs none (his own icon, or none). A company's logo that several connections show is kept once, in company-logos/.
 */
public final class Logos {
    private Logos() {}

    /** A logo by its short name: an installed add-on's logos/, then static/graphics/company-logos/, then site-logos/ ({@link AddOns#logo}). */
    public static String find(String name) { return AddOns.logo(name); }

    /** A site's picture: the owner's own icon, else its config's logo (a site without one: its id), else today's fallback, a model on this
     *  computer's own picture. */
    public static String forSite(String id, Map<String, Object> o) {
        String own = SiteSettings.icon(id);
        if (!own.isEmpty() && Files.isRegularFile(Config.ud().resolve(own))) return "/user-data/" + own;
        String found = find(Config.siteLogos().getOrDefault(id, id));
        return !found.isEmpty() ? found : Util.truthy(o, Keys.LOCAL) ? Util.str(o, Keys.ICON) : "";
    }
}
