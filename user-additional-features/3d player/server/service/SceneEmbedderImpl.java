package pixelstudios.addons.player3d.service;

import pixelstudios.addons.AddOns;
import pixelstudios.config.Config;
import pixelstudios.addons.player3d.api.SceneEmbedder;
import pixelstudios.addons.player3d.dao.ModelFiles;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Putting the player inside a scene about to be rendered: the renderer takes one HTML page and nothing else. */
public final class SceneEmbedderImpl implements SceneEmbedder {
    /** page/runtime/'s scripts, in the order they load: a rendered scene gets them joined. */
    /** page/worlds/'s scripts that dress a model made of something (the Surface section, 2026-12-27), in the order they load. */
    private static final java.util.List<String> SURFACES = java.util.List.of("world-looks", "world-motion", "surface-materials", "world-surface");
    private static final java.util.List<String> RUNTIME = java.util.List.of("three-loader", "skeleton-names", "face-and-keys", "wearables", "model", "orbit", "scene-driver");

    /** (code review 2026-12-08 #35) What the scene renderer takes in one request (hyperframes-render/serve.js). */
    static final long RENDER_MAX = 20_000_000;
    // ---------------------------------------------------------------------------------------------------- inside a scene
    private static final Pattern LAND = Pattern.compile("class=\"ps3d-land\"");
    private static final Pattern MODEL_REF = Pattern.compile("data-ps3d=\"([^\"]+\\.(?:glb|gltf))\"");

    /** The scene's 3D characters: each model's file goes inside the page (base64), with the runtime and three.js, and one script
     *  starts them (they draw themselves from the renderer's time). A 3D scene behind it (page/stages/) brings its land's own scripts and its cast too ({@link LandPacker}).
     *  A scene with neither is returned as it is. */
    @Override public String expand(String html) throws IOException {
        Matcher m = MODEL_REF.matcher(html);
        Map<String, String> keys = new LinkedHashMap<>();   // address → key
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String url = m.group(1);
            String rel = java.net.URLDecoder.decode(url.replaceFirst("^/?user-data/", "").replace("+", "%2B"), StandardCharsets.UTF_8);
            Path f = Config.ud().resolve(rel).normalize();
            if (!f.startsWith(ModelFiles.modelsDir().normalize()) || !Files.isRegularFile(f)) { m.appendReplacement(out, Matcher.quoteReplacement(m.group())); continue; }
            String key = keys.computeIfAbsent(f.toString(), k -> "m" + keys.size());
            m.appendReplacement(out, Matcher.quoteReplacement("data-ps3d=\"" + key + "\""));
        }
        m.appendTail(out);
        Matcher lands = LAND.matcher(html);
        boolean hasLands = lands.find();
        if (keys.isEmpty() && !hasLands) return html;
        Path page = AddOns.folder("3d-player").resolve("page");
        StringBuilder models = new StringBuilder("{");
        for (Map.Entry<String, String> e : keys.entrySet())
            models.append(models.length() > 1 ? "," : "").append('"').append(e.getValue()).append("\":\"").append(ModelFiles.packed(Path.of(e.getKey()))).append('"');
        models.append('}');
        String b64 = "{\"three\":\"" + ModelFiles.packed(page.resolve("vendor/three.module.js")) + "\",\"gltf\":\"" + ModelFiles.packed(page.resolve("vendor/GLTFLoader.js")) + "\",\"bgu\":\"" + ModelFiles.packed(page.resolve("vendor/BufferGeometryUtils.js")) + "\"}";
        StringBuilder code = new StringBuilder(RenderLists.script());   // (2027-01-02) the materials' values, as the page has them (lists/3d-*.json)
        for (String part : SURFACES) code.append(Files.readString(page.resolve("worlds/" + part + ".js"))).append('\n');   // so a model made of something is dressed as it says
        for (String part : RUNTIME) code.append(Files.readString(page.resolve("runtime/" + part + ".js"))).append('\n');
        String runtime = code.toString().replace("</script", "<\\/script"), stages = hasLands ? LandPacker.scripts(html, page) : "", glbs = hasLands ? LandPacker.models(html) : "";
        long total = (long) models.length() + b64.length() + runtime.length() + out.length() + stages.length() + glbs.length();   // (code review 2026-12-08 #35)
        if (total > RENDER_MAX)
            throw new IOException("the scene's 3D characters are too big to render together (" + mb(total) + " MB packed; the renderer takes " + mb(RENDER_MAX)
                    + " MB). Use a smaller model (fewer polygons, smaller textures) or fewer 3D characters in this scene.");
        return out + "\n<script>" + runtime + "</script>\n" + (keys.isEmpty() ? "" : "<script>PS3D.boot(" + b64 + "," + models + ");</script>")
                + (hasLands ? "\n<script>" + stages + "</script>\n<script>PS3D.bootLands(" + (keys.isEmpty() ? b64 : "null") + "," + glbs + ");</script>" : "");
    }

    static String mb(long bytes) { return String.format(java.util.Locale.ROOT, "%.1f", bytes / 1e6); }
}
