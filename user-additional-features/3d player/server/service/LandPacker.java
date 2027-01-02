package pixelstudios.addons.player3d.service;

import pixelstudios.addons.AddOns;
import pixelstudios.addons.player3d.dao.ModelFiles;
import pixelstudios.catalog.api.CatalogFiles;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What a 3D scene behind a scene needs to be drawn by the renderer: the scripts that build its land and play it, and its cast's models. The scripts are the
 * studio page's own, in one function, so a render is made by the same code as the preview; a kind of land brings the scripts its add-on lists.
 */
final class LandPacker {
    private LandPacker() {}

    private static final Pattern KIT = Pattern.compile("data-ps3d-kit=\"([a-z0-9-]+)\""), GLBS = Pattern.compile("data-ps3d-glbs=\"([^\"]*)\""), PICTURES = Pattern.compile("data-ps3d-pictures=\"([^\"]*)\"");
    private static final List<String> WORLDS = List.of("world-looks", "world-motion", "surface-materials", "world-surface", "world-3d", "world-light"), PICTURES_ON = List.of("cut", "words", "land-pictures"), 
        STAGES = List.of("stage-ground", "stage-movers", "stage-rides", "stage-props", "stage-gestures", "stage-actors", "stage-effects", "stage-lens", "stage-style", "stage-play");

    /** The scripts, ready to stand in a script element. page: the 3D player's own page folder. */
    static String scripts(String html, Path page) throws IOException {
        StringBuilder code = new StringBuilder("(function () {\nconst S = { images: [] }, ADDONS = {}, prefs = {};\n");
        code.append(RenderLists.script());   // (2027-01-02) the lands', looks' and towns' values, as the page has them
        code.append(Files.readString(Config.staticDir().resolve("js/ui/setting-rows.js"))).append('\n');
        for (String part : WORLDS) code.append(Files.readString(page.resolve("worlds/" + part + ".js"))).append('\n');
        for (String part : PICTURES_ON) code.append(Files.readString(page.resolve("pictures-on/" + part + ".js"))).append('\n');
        for (String part : STAGES) code.append(Files.readString(page.resolve("stages/" + part + ".js"))).append('\n');
        Set<String> kits = new LinkedHashSet<>();
        for (Matcher m = KIT.matcher(html); m.find(); ) kits.add(m.group(1));
        for (String kit : kits) {
            Path folder = AddOns.folder(kit);
            if (folder == null || !Files.isRegularFile(folder.resolve("addon.json"))) throw new IOException("the add-on that makes this scene's 3D land (" + kit + ") isn't in this studio");
            for (Object script : Util.list(Util.map(Json.parse(Files.readString(folder.resolve("addon.json")))).get("scripts"))) {
                Path file = folder.resolve(String.valueOf(script)).normalize();
                if (file.startsWith(folder) && Files.isRegularFile(file)) code.append(Files.readString(file)).append('\n');
            }
        }
        return code.append("})();").toString().replace("</script", "<\\/script");
    }

    /** The cast's models and the pictures on the land, {address: file, packed}: only files of the 3D models folder and of the studio's pictures. */
    static String models(String html) throws IOException {
        Map<String, Object> out = new LinkedHashMap<>();
        pack(GLBS.matcher(html), ModelFiles.modelsDir(), out);
        pack(PICTURES.matcher(html), CatalogFiles.get().picturesDir(), out);
        return Json.write(out);
    }

    /** The files a list in the page names, each once, when they are inside this folder. */
    private static void pack(Matcher lists, Path folder, Map<String, Object> out) throws IOException {
        while (lists.find())
            for (Object one : Util.list(Json.parse(lists.group(1).replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")))) {
                String at = String.valueOf(one).replaceFirst("^/?user-data/", "");
                Path file = Config.ud().resolve(URLDecoder.decode(at.replace("+", "%2B"), StandardCharsets.UTF_8)).normalize();
                if (Util.inside(file, folder) && Files.isRegularFile(file)) out.put("/user-data/" + at, ModelFiles.packed(file));
            }
    }
}
