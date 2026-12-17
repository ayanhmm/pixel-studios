package pixelstudios.addons.player3d.sculta;

import pixelstudios.util.Log;
import pixelstudios.addons.player3d.api.Player3dKeys;
import pixelstudios.util.Keys;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.addons.AddOns;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The 3D player's Sculta prop maker (2026-12-09): props made with Sculta (GPL-3.0, optional, in this folder only). Each prop is a recipe,
 * a data file in recipes/ (sliders and a Sculta script with {slider} places); the page builds the .glb from it (page/sculta-engine.js) and
 * imports it as a 3D thing through the 3D player. This folder shares no code with the other add-ons (its licence is the GPL). This part only
 * lists the recipes, so a new prop is a new file in the folder and no code: {@code GET /api/sculta-prop-maker/recipes → {recipes}}.
 * A recipe that can't be read, or is not shaped right, is left out (and said on the server's log).
 */
public final class ScultaPropMakerAddOn implements AddOns.Server {
    public ScultaPropMakerAddOn() {}

    static final long MAX_RECIPE = 64_000;

    @Override public Response route(Request q) {
        if (q.is("GET", "sculta-prop-maker", "recipes")) {
            List<Object> all = recipes(AddOns.folder("sculta-prop-maker").resolve("recipes"));
            all.addAll(recipes(own()));
            return Response.ok(Util.obj(Keys.RECIPES, all));
        }
        if (q.is("POST", "sculta-prop-maker", "recipes")) return keep(Util.map(q.body().get(Keys.RECIPE)));
        return null;
    }

    /** The owner's recipes (drawn from scratch), in the studio's user data. */
    private static Path own() { return Config.ud().resolve("sculta-prop-maker").resolve("recipes"); }

    private static synchronized Response keep(Map<String, Object> r) {
        try {
            String base = Util.str(r, Keys.NAME).toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
            base = "my-" + (base.length() > 20 ? base.substring(0, 20) : base);
            Path dir = own();
            Files.createDirectories(dir);
            String id = base;
            for (int n = 2; Files.exists(dir.resolve(id + ".json")); n++) id = base + "-" + n;
            r.put(Keys.ID, id);
            String bad = recipeError(r), text = Json.write(r);
            if (bad == null && text.length() > MAX_RECIPE) bad = "it is too big";
            if (bad != null) return Response.err(400, "That recipe can't be kept: " + bad + ".");
            Files.writeString(dir.resolve(id + ".json"), text);
            return Response.ok(Util.obj(Keys.RECIPE, r));
        } catch (IOException e) { return Response.err(500, "The recipe couldn't be saved: " + e.getMessage()); }
    }

    /** The recipes in a folder, by file name; a file that isn't a valid recipe is skipped. */
    static List<Object> recipes(Path dir) {
        List<Object> out = new ArrayList<>();
        List<Path> files = new ArrayList<>();
        if (!Files.isDirectory(dir)) return out;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.json")) { for (Path f : ds) files.add(f); }
        catch (IOException e) { Log.warn("Sculta prop maker: " + e.getMessage()); return out; }
        files.sort(null);
        for (Path f : files) {
            try {
                if (Files.size(f) > MAX_RECIPE) throw new IOException("over " + MAX_RECIPE + " bytes");
                Map<String, Object> r = Util.map(Json.parse(Files.readString(f)));
                String bad = recipeError(r);
                if (bad != null) throw new IOException(bad);
                out.add(r);
            } catch (IOException | RuntimeException e) { Log.warn("Sculta prop maker: the recipe " + f.getFileName() + " was left out (" + e.getMessage() + ")"); }
        }
        return out;
    }

    /** What is wrong with a recipe's outer shape (null: fine); its parts and expressions are checked when it is built. */
    static String recipeError(Map<String, Object> r) {
        if (!Util.str(r, Keys.ID).matches("[a-z][a-z0-9-]{0,30}")) return "its id must be lower-case letters, digits and -";
        if (Util.str(r, Keys.NAME).isBlank() || Util.str(r, Keys.NAME).length() > 40) return "it needs a name of up to 40 characters";
        if (!(r.get(Keys.PARAMS) instanceof List<?> ps) || ps.size() > 16) return "params is a list of up to 16 sliders";
        for (Object o : ps) {
            Map<String, Object> p = Util.map(o);
            String type = Util.str(p, Keys.TYPE);
            if (!Util.str(p, Keys.KEY).matches("[a-z][a-zA-Z0-9]{0,20}") || Util.str(p, Keys.LABEL).isBlank()) return "each slider has a key and a label";
            if (type.equals("number")) { for (String k : List.of("min", "max", "step", "def")) if (!(p.get(k) instanceof Number)) return "a number slider has min, max, step and def"; }
            else if (type.equals("choice")) { if (!(p.get(Keys.OPTIONS) instanceof List<?> op) || op.isEmpty() || !op.contains(p.get(Player3dKeys.DEF)) || !(p.get(Player3dKeys.MAP) instanceof Map<?, ?>)) return "a choice has options, a def among them and a map of their colours"; }
            else if (type.equals("color")) { if (!Util.str(p, Player3dKeys.DEF).matches("#[0-9a-fA-F]{6}")) return "a colour's def is #rrggbb"; }
            else return "a slider's type is number, choice or color";
        }
        if (!(r.get(Keys.SCRIPT) instanceof List<?> sc) || sc.isEmpty() || sc.size() > 40) return "script is a list of 1 to 40 lines";
        return null;
    }
}
