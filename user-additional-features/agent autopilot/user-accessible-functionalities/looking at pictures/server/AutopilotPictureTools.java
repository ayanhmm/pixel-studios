package pixelstudios.addons.autopilot.lookingpictures;

import pixelstudios.util.ProgramFinder;
import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.chat.AutopilotPageRunner;
import pixelstudios.addons.autopilot.tools.AutopilotContext;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.util.Keys;
import pixelstudios.addons.AddOns;
import pixelstudios.store.Store;
import pixelstudios.config.Config;
import pixelstudios.util.Util;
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
 * Permissions tab says to contact the app administrator. The shared helpers are in the add-on's AutopilotTools.
 */
public final class AutopilotPictureTools implements AddOns.Server, AutopilotTools.Part {
    static final List<AutopilotTools.Tool> TOOLS = List.of(
        new AutopilotTools.Tool("look_at_picture", "pictures", "Look at a Catalog picture (PNG, JPEG, WebP, or an SVG drawing: drawn as a picture first) with a model that can see, and answer a question about it. Use it after drawing or changing a picture, to check it before you finish.",
            AutopilotTools.schema("image_id", "string", "The picture's id (img-…), or a video's or project's own copy of one (s-…)", true, "question", "string", "What to look for", true, "variant", "string", "A variant's id or name (else the default look)", false)));
    @Override public List<AutopilotTools.Tool> tools() { return TOOLS; }

    @Override public String summary(String name, Map<String, Object> a) { return name.equals("look_at_picture") ? "Looked at picture " + Util.str(a, Keys.IMAGE_ID) : null; }

    @Override public AutopilotTools.Out run(AutopilotContext ctx, String name, Map<String, Object> a) throws IOException {
        return name.equals("look_at_picture") ? lookAt(ctx, Util.str(a, Keys.IMAGE_ID), Util.str(a, AutopilotKeys.QUESTION), Util.str(a, Keys.VARIANT)) : AutopilotTools.Out.err("No tool " + name);
    }

    private static AutopilotTools.Out lookAt(AutopilotContext ctx, String id, String question, String variant) {
        Map<String, Object> img;
        synchronized (Store.LOCK) { img = Store.IMAGES.get(id); img = img == null ? ownCopy(id) : new LinkedHashMap<>(img); }
        if (img == null) return AutopilotTools.Out.err("No picture " + id + ". search_catalog finds them.");
        String file = Util.str(img, Keys.FILE), what = Util.str(img, Keys.NAME);
        if (!variant.isBlank()) {
            Map<String, Object> v = null;
            for (Map<String, Object> x : Util.maps(img.get(Keys.VARIANTS))) if (Util.str(x, Keys.ID).equals(variant) || Util.str(x, Keys.NAME).equalsIgnoreCase(variant)) v = x;
            if (v == null) return AutopilotTools.Out.err("“" + what + "” has no variant " + variant + ".");
            file = Util.str(v, Keys.FILE); what += " → " + Util.str(v, Keys.NAME);
        }
        if (file.isBlank()) return AutopilotTools.Out.err("The card “" + what + "” (" + id + ") has no picture yet: find one in the Catalog or make one for it.");
        String low = file.toLowerCase(Locale.ROOT);
        String mime = low.endsWith(".png") ? "image/png" : low.endsWith(".jpg") || low.endsWith(".jpeg") ? "image/jpeg" : low.endsWith(".webp") ? "image/webp" : low.endsWith(".svg") ? "image/png" : "";
        if (mime.isEmpty()) return AutopilotTools.Out.err("Only pictures and SVG drawings can be shown to a model that sees; this one is " + file + ". Its details: "
                + AutopilotTools.json(Util.clean(Util.obj(Keys.NAME, Util.str(img, Keys.NAME), Keys.DESCRIPTION, Util.str(img, Keys.DESCRIPTION), Keys.TAGS, img.get(Keys.TAGS)))));
        Path tmp = null;
        try {
            Path p = Config.ud().resolve(file).normalize();
            if (!p.startsWith(Config.ud().normalize()) || !Files.isRegularFile(p)) return AutopilotTools.Out.err("Its file is missing.");
            if (low.endsWith(".svg")) {   // (2026-12-09, found testing: Auto-pilot couldn't check its own drawings)
                tmp = svgToPng(p);
                if (tmp == null) return AutopilotTools.Out.err("The SVG couldn't be drawn as a picture (it needs Google Chrome, or rsvg-convert).");
                p = tmp;
            }
            if (Files.size(p) > 4_500_000) return AutopilotTools.Out.err("The picture is too big to send (over 4.5 MB).");
            boolean drawing = low.endsWith(".svg");
            AutopilotTools.Out seen = ctx.look(Util.obj(Keys.MIME, mime, AutopilotKeys.B64, Base64.getEncoder().encodeToString(Files.readAllBytes(p))), "Picture " + id + " (" + what + "). " + question + (drawing ? VERDICT : ""));
            return drawing && !seen.error() ? judged(seen, id) : seen;
        } catch (IOException e) { return AutopilotTools.Out.err("Couldn't read it: " + e.getMessage()); }
        finally { if (tmp != null) try { Files.deleteIfExists(tmp); } catch (IOException ignored) { /* a temp file */ } }
    }

    /**
     * (2026-12-24, found in a real run) Asked only to describe a drawing, the model said "no distinct mouth, no distinct neck" in a
     * long friendly text, and the chat model read it as "looks great". So a drawing's look ends in a verdict, which goes first in the answer.
     */
    static final String VERDICT = "\n\nThen judge this drawing as a strict art director. If it is a person or an animal: can you clearly see two eyes, a nose, a mouth and a neck, with nothing (body, armour, clothes, hair) over the face? "
            + "Does every arm and leg join the body? Are the clothes recognisable clothes, not a plain coloured block? For any drawing: is it what its name says, with nothing broken or floating? "
            + "End with one last line, exactly VERDICT: GOOD, or VERDICT: FIX followed by what is wrong. Any no above means FIX.";

    static AutopilotTools.Out judged(AutopilotTools.Out seen, String id) {
        String text = seen.text();
        int at = text.toUpperCase(Locale.ROOT).lastIndexOf("VERDICT:");
        if (at < 0) return seen;
        String verdict = text.substring(at + 8).replace("*", "").strip();
        if (!verdict.toUpperCase(Locale.ROOT).startsWith("FIX")) return seen;
        return AutopilotTools.Out.ok("NOT GOOD ENOUGH TO USE YET: " + verdict.substring(3).replaceFirst("^[\\s:—–-]+", "") + "\nMend it (change_drawing on " + id + ", or use another character from the Catalog) and look again before you put it in a video.\n\n" + text);
    }

    /** (2026-12-24, found in a real run: the review of a video could look at none of its cards) A video (and a project) keeps its own copy of each card, under its own id. */
    private static Map<String, Object> ownCopy(String id) {
        if (id.isBlank()) return null;
        for (var owners : List.of(Store.REELS, Store.PROJECTS))   // (a project's cards too: found in a real run)
            for (Map<String, Object> owner : owners.values())
                for (Map<String, Object> x : Util.maps(owner.get(Keys.IMAGES))) if (Util.str(x, Keys.ID).equals(id)) {
                    Map<String, Object> copy = new LinkedHashMap<>(x);
                    copy.put(Keys.FILE, Util.str(x, Keys.IMAGE));
                    return copy;
                }
        return null;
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
        Path chrome = AutopilotPageRunner.CHROME, profile = Files.createTempDirectory("ap-look-chrome-");
        try {
            if (Files.isExecutable(chrome)) {
                Process pr = new ProcessBuilder(chrome.toString(), "--headless=new", "--disable-gpu", "--no-first-run", "--user-data-dir=" + profile, "--allow-file-access-from-files",
                        "--hide-scrollbars", "--window-size=" + W + "," + H, "--screenshot=" + out, page.toUri().toString()).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
                if (!pr.waitFor(40, java.util.concurrent.TimeUnit.SECONDS)) pr.destroyForcibly();
                if (Files.size(out) > 0) return out;
            }
            Path rs = ProgramFinder.find("rsvg-convert");
            if (rs != null) {
                Process pr = new ProcessBuilder(rs.toString(), "-w", String.valueOf(W), "-b", "white", "-o", out.toString(), svg.toString()).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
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
