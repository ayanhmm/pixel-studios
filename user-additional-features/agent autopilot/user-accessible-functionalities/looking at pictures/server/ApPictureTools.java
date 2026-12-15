package pixelstudios.addons.autopilot.lookingpictures;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.chat.ApPageRunner;
import pixelstudios.addons.autopilot.tools.ApCtx;
import pixelstudios.addons.autopilot.tools.ApTools;
import pixelstudios.util.Keys;
import pixelstudios.addons.AddOns;
import pixelstudios.store.Store;
import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Auto-pilot: looking at pictures (2026-12-09, owner). One of Auto-pilot's groups of tools, in a folder of its own under the agent
 * autopilot add-on's user-accessible-functionalities/. Without this folder the group has no tools, and Auto-pilot's
 * Permissions tab says to contact the app administrator. The shared helpers are in the add-on's ApTools.
 */
public final class ApPictureTools implements AddOns.Server, ApTools.Part {
    static final List<ApTools.Tool> TOOLS = List.of(
        new ApTools.Tool("look_at_picture", "pictures", "Look at a Catalog picture (PNG, JPEG, WebP, or an SVG drawing: drawn as a picture first) with a model that can see, and answer a question about it. Use it after drawing or changing a picture, to check it before you finish.",
            ApTools.schema("image_id", "string", "The picture's id (img-…)", true, "question", "string", "What to look for", true, "variant", "string", "A variant's id or name (else the default look)", false)));
    @Override public List<ApTools.Tool> tools() { return TOOLS; }

    @Override public String summary(String name, Map<String, Object> a) { return name.equals("look_at_picture") ? "Looked at picture " + U.str(a, Keys.IMAGE_ID) : null; }

    @Override public ApTools.Out run(ApCtx ctx, String name, Map<String, Object> a) throws IOException {
        return name.equals("look_at_picture") ? lookAt(ctx, U.str(a, Keys.IMAGE_ID), U.str(a, AutopilotKeys.QUESTION), U.str(a, Keys.VARIANT)) : ApTools.Out.err("No tool " + name);
    }

    private static ApTools.Out lookAt(ApCtx ctx, String id, String question, String variant) {
        Map<String, Object> img;
        synchronized (Store.LOCK) { img = Store.IMAGES.get(id); img = img == null ? null : new LinkedHashMap<>(img); }
        if (img == null) return ApTools.Out.err("No picture " + id + ". search_catalog finds them.");
        String file = U.str(img, Keys.FILE), what = U.str(img, Keys.NAME);
        if (!variant.isBlank()) {
            Map<String, Object> v = null;
            for (Map<String, Object> x : U.maps(img.get(Keys.VARIANTS))) if (U.str(x, Keys.ID).equals(variant) || U.str(x, Keys.NAME).equalsIgnoreCase(variant)) v = x;
            if (v == null) return ApTools.Out.err("“" + what + "” has no variant " + variant + ".");
            file = U.str(v, Keys.FILE); what += " → " + U.str(v, Keys.NAME);
        }
        String low = file.toLowerCase(Locale.ROOT);
        String mime = low.endsWith(".png") ? "image/png" : low.endsWith(".jpg") || low.endsWith(".jpeg") ? "image/jpeg" : low.endsWith(".webp") ? "image/webp" : low.endsWith(".svg") ? "image/png" : "";
        if (mime.isEmpty()) return ApTools.Out.err("Only pictures and SVG drawings can be shown to a model that sees; this one is " + file + ". Its details: "
                + ApTools.json(U.clean(U.obj(Keys.NAME, U.str(img, Keys.NAME), Keys.DESCRIPTION, U.str(img, Keys.DESCRIPTION), Keys.TAGS, img.get(Keys.TAGS)))));
        Path tmp = null;
        try {
            Path p = Config.ud().resolve(file).normalize();
            if (!p.startsWith(Config.ud().normalize()) || !Files.isRegularFile(p)) return ApTools.Out.err("Its file is missing.");
            if (low.endsWith(".svg")) {   // (2026-12-09, found testing: Auto-pilot couldn't check its own drawings)
                tmp = svgToPng(p);
                if (tmp == null) return ApTools.Out.err("The SVG couldn't be drawn as a picture (it needs Google Chrome, or rsvg-convert).");
                p = tmp;
            }
            if (Files.size(p) > 4_500_000) return ApTools.Out.err("The picture is too big to send (over 4.5 MB).");
            return ctx.look(U.obj(Keys.MIME, mime, AutopilotKeys.B64, Base64.getEncoder().encodeToString(Files.readAllBytes(p))), "Picture " + id + " (" + what + "). " + question);
        } catch (IOException e) { return ApTools.Out.err("Couldn't read it: " + e.getMessage()); }
        finally { if (tmp != null) try { Files.deleteIfExists(tmp); } catch (IOException ignored) { /* a temp file */ } }
    }

    /** An SVG drawn as a PNG (about 768 px on its long side, on white): headless Chrome, else rsvg-convert; null when neither can. */
    static Path svgToPng(Path svg) throws IOException {
        Path out = Files.createTempFile("ap-look-", ".png");
        String text = Files.readString(svg);
        double w = 0, h = 0;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("viewBox\\s*=\\s*[\"']\\s*[-\\d.]+[ ,]+[-\\d.]+[ ,]+([\\d.]+)[ ,]+([\\d.]+)").matcher(text);
        if (m.find()) { w = Double.parseDouble(m.group(1)); h = Double.parseDouble(m.group(2)); }
        if (w <= 0 || h <= 0) { w = 1; h = 1; }
        int W = (int) Math.round(w >= h ? 768 : 768 * w / h), H = (int) Math.round(h >= w ? 768 : 768 * h / w);
        Path page = Files.createTempFile("ap-look-", ".html");
        Files.writeString(page, "<!doctype html><html><body style='margin:0;background:#fff'><img src='" + svg.toUri() + "' style='display:block;width:" + W + "px;height:" + H + "px'></body></html>");
        Path chrome = ApPageRunner.CHROME, profile = Files.createTempDirectory("ap-look-chrome-");
        try {
            if (Files.isExecutable(chrome)) {
                Process pr = new ProcessBuilder(chrome.toString(), "--headless=new", "--disable-gpu", "--no-first-run", "--user-data-dir=" + profile, "--allow-file-access-from-files",
                        "--hide-scrollbars", "--window-size=" + W + "," + H, "--screenshot=" + out, page.toUri().toString()).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
                if (!pr.waitFor(40, java.util.concurrent.TimeUnit.SECONDS)) pr.destroyForcibly();
                if (Files.size(out) > 0) return out;
            }
            for (String rs : List.of("/opt/homebrew/bin/rsvg-convert", "/usr/local/bin/rsvg-convert", "/usr/bin/rsvg-convert")) if (Files.isExecutable(Path.of(rs))) {
                Process pr = new ProcessBuilder(rs, "-w", String.valueOf(W), "-b", "white", "-o", out.toString(), svg.toString()).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
                if (!pr.waitFor(40, java.util.concurrent.TimeUnit.SECONDS)) pr.destroyForcibly();
                if (Files.size(out) > 0) return out;
            }
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        finally {
            Files.deleteIfExists(page);
            try (var walk = Files.walk(profile)) { walk.sorted(java.util.Comparator.reverseOrder()).forEach(f -> { try { Files.deleteIfExists(f); } catch (IOException ignored) { /* temp */ } }); }
        }
        Files.deleteIfExists(out);
        return null;
    }
}
