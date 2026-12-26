package pixelstudios.addons.autopilot.tools;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * One kind of work an open Auto-pilot page does for a tool (a picture drawn with WebGL, a movement fitted, a pack imported): every kind there is, in one
 * place (2026-12-26: its words were written in four). A tool asks for one with {@link #ask}; the page does it (page/page-jobs.js, JOBS: the same ids,
 * checked by the page check "Auto-pilot's page jobs"); the chat's words about it come from here.
 *
 * @param id     the job's kind
 * @param doing  "Making the 3D prop"
 * @param noun   "The 3D prop"
 * @param saves  what it leaves: picture, movement, or cards (a studio pack's)
 */
public record PageJobKind(String id, String doing, String noun, String saves) {
    public static final List<PageJobKind> ALL = List.of(
        new PageJobKind("character3d", "Saving the 3D character", "The 3D character", "picture"),
        new PageJobKind("prop3d", "Making the 3D prop", "The 3D prop", "picture"),
        new PageJobKind("pictures3d", "Putting the pictures on", "The 3D thing", "picture"),
        new PageJobKind("movement3d", "Making the movement", "The movement", "movement"),
        new PageJobKind("world3d", "Making the 3D world", "The 3D world", "picture"),
        new PageJobKind("scene3d", "Making the 3D scene", "The 3D scene", "picture"),
        new PageJobKind("blockyprop", "Making the blocky prop", "The blocky prop", "picture"),
        new PageJobKind("blockyworld", "Making the blocky world", "The blocky world", "picture"),
        new PageJobKind("blockychar", "Making the blocky character", "The blocky character", "picture"),
        new PageJobKind("cover", "Making the cover", "The cover", "picture"),
        new PageJobKind("pack", "Importing the studio pack", "The studio pack", "cards"));

    /** The kind with this id; null for a video's build (which has a video, and words of its own). */
    public static PageJobKind of(String id) { for (PageJobKind k : ALL) if (k.id().equals(id)) return k; return null; }

    public boolean picture() { return saves.equals("picture"); }

    /** What the chat says once the page has reported: saved (as what), or failed (and why). */
    public String said(String title, boolean done, Map<String, Object> report, String failed) {
        String t = "“" + title + "”";
        if (!done) return doing + " " + t + " failed" + failed.replaceFirst("^, failed", "").replaceFirst("\\.$", "") + ".";
        return switch (saves) {
            case "picture" -> noun + " " + t + " is saved to Catalog → Images as picture " + Util.str(report, Keys.IMAGE) + "."
                    + (Util.str(report, Keys.VIDEO).isBlank() ? "" : " Its camera flight is saved to Catalog → Videos as " + Util.str(report, Keys.VIDEO) + ".")
                    + (Util.list(report.get("look")).isEmpty() ? "" : " Look at: " + Util.cut(String.join(" ", Util.list(report.get("look")).stream().map(String::valueOf).toList()), 900));
            case "movement" -> noun + " " + t + " is saved as movement " + Util.str(report, Keys.MOVEMENT) + ".";
            default -> noun + " " + t + ": " + Util.list(report.get(Keys.MADE)).size() + " card(s) imported" + failed + ".";
        };
    }

    /** A tool's answer that asks a page to do it: its title, what to make, and the description, tags and other names the call gave. */
    public static AutopilotTools.Out ask(String kind, String title, Map<String, Object> spec, Map<String, Object> a) {
        List<Object> aliases = new ArrayList<>(Util.list(a.get(Keys.ALIASES)));
        String image = Util.str(a, Keys.IMAGE_ID);
        return new AutopilotTools.Out(of(kind).noun() + " waits for an Auto-pilot page to make it (the studio opens a hidden one itself when none is open); call wait_for_page_jobs to see when it is done, and its id.", false, null,
                Util.clean(Util.obj(Keys.KIND, kind, Keys.TITLE, title, Keys.SPEC, spec, Keys.IMAGE, image.isBlank() ? null : image, Keys.DESCRIPTION, Util.str(a, Keys.DESCRIPTION).strip(),
                        Keys.TAGS, a.get(Keys.TAGS), Keys.ALIASES, aliases.isEmpty() ? null : aliases)));
    }
}
