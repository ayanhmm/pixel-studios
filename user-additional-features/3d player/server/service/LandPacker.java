package pixelstudios.addons.player3d.service;

import pixelstudios.addons.AddOns;
import pixelstudios.addons.player3d.dao.ModelFiles;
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

    private static final Pattern KIT = Pattern.compile("data-ps3d-kit=\"([a-z0-9-]+)\""), GLBS = Pattern.compile("data-ps3d-glbs=\"([^\"]*)\"");
    private static final List<String> WORLDS = List.of("world-looks", "world-3d", "world-light"), STAGES = List.of("stage-ground", "stage-actors", "stage-play");

    /** The scripts, ready to stand in a script element. page: the 3D player's own page folder. */
    static String scripts(String html, Path page) throws IOException {
        StringBuilder code = new StringBuilder("(function () {\nconst S = { images: [] }, ADDONS = {}, prefs = {};\n");
        code.append(Files.readString(Config.staticDir().resolve("js/ui/setting-rows.js"))).append('\n');
        for (String part : WORLDS) code.append(Files.readString(page.resolve("worlds/" + part + ".js"))).append('\n');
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

    /** The cast's models, {address: file, packed}: only files of the 3D models folder. */
    static String models(String html) throws IOException {
        Map<String, Object> out = new LinkedHashMap<>();
        for (Matcher m = GLBS.matcher(html); m.find(); )
            for (Object model : Util.list(Json.parse(m.group(1).replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")))) {
                Path file = Config.ud().resolve(URLDecoder.decode(String.valueOf(model).replace("+", "%2B"), StandardCharsets.UTF_8)).normalize();
                if (Util.inside(file, ModelFiles.modelsDir()) && Files.isRegularFile(file)) out.put("/user-data/" + model, ModelFiles.packed(file));
            }
        return Json.write(out);
    }
}
