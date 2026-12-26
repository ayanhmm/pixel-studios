package pixelstudios.addons.autopilot.covers;

import pixelstudios.addons.autopilot.tools.AutopilotContext;
import pixelstudios.addons.autopilot.tools.AutopilotRouteTools;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.addons.autopilot.tools.PageJobKind;
import pixelstudios.addons.AddOns;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot: covers (2026-12-26): the Cover maker's desk for Auto-pilot. One of Auto-pilot's folders of tools, in the group "Pictures and cards". The
 * templates are the Cover maker's own (its route); drawing a cover is a page job (the page draws it, as the desk does).
 */
public final class AutopilotCoverTools implements AddOns.Server, AutopilotTools.Part {
    static final List<AutopilotTools.Tool> TOOLS = List.of(
        new AutopilotTools.Tool("list_cover_templates", "images", "The cover templates there are (the Cover maker's and the owner's): id, name, what it is, its size in pixels and how many characters it places. Read it before make_cover.", AutopilotTools.schema()),
        new AutopilotTools.Tool("make_cover", "images", "Make a cover (a YouTube thumbnail, a Shorts or Instagram cover) from a template, and save it to Catalog → Images with the tag thumbnail, so it can be picked as any video's thumbnail. place is the background's picture id and characters the characters' picture ids, in the template's order (pictures with a see-through background); look at them first. Then wait_for_page_jobs for its picture id, and look at it.",
            AutopilotTools.schema("name", "string", "Its name (≤ 80)", true, "template", "string", "A template id from list_cover_templates", true, "title", "string", "The words on it (≤ 120); left out = none", false, "place", "string", "The background's picture id", true,
                "characters", "array", "Picture ids for the character places, in order", false, "description", "string", "What it shows, 20–2,000 characters", true, "tags", "array", "2–12 tags: what it is about", true, "aliases", "array", "Other names", false)));

    @Override public List<AutopilotTools.Tool> tools() { return TOOLS; }
    @Override public String needs() { return "cover-maker"; }

    @Override public String summary(String name, Map<String, Object> a) {
        return name.equals("make_cover") ? "Asked to make the cover " + Util.cut(Util.str(a, Keys.NAME), 60) : "Read the cover templates";
    }

    @Override public AutopilotTools.Out run(AutopilotContext ctx, String name, Map<String, Object> a) throws IOException {
        Response r = AutopilotTools.api("GET", null, "cover-maker", "templates");
        if (r.status() != 200) return AutopilotTools.Out.err("The Cover maker add-on isn't installed. Contact the app administrator to get it.");
        List<Map<String, Object>> all = Util.maps(Util.map(r.body()).get("templates"));
        if (name.equals("list_cover_templates")) {
            List<Object> out = new ArrayList<>();
            for (Map<String, Object> t : all) out.add(Util.obj(Keys.ID, Util.str(t, Keys.ID), Keys.NAME, Util.str(t, Keys.NAME), Keys.DESCRIPTION, Util.str(t, Keys.DESCRIPTION), "size", t.get("size") == null ? "1280×720" : t.get("size"), "characters", (long) places(t)));
            return AutopilotTools.Out.ok(AutopilotTools.part(AutopilotTools.json(out), a));
        }
        String nm = Util.str(a, Keys.NAME).strip(), id = Util.str(a, "template");
        if (nm.isEmpty() || nm.length() > 80) return AutopilotTools.Out.err("Give it a name of at most 80 characters.");
        if (Util.str(a, Keys.TITLE).length() > 120) return AutopilotTools.Out.err("The title is at most 120 characters.");
        Map<String, Object> t = all.stream().filter(x -> Util.str(x, Keys.ID).equals(id)).findFirst().orElse(null);
        if (t == null) return AutopilotTools.Out.err("No cover template " + id + ". list_cover_templates shows them.");
        List<Object> chars = Util.list(a.get("characters"));
        if (chars.size() > places(t)) return AutopilotTools.Out.err("This template places " + places(t) + " character(s).");
        String bad = AutopilotRouteTools.detailsProblem(name, a);
        if (bad != null) return AutopilotTools.Out.err(bad);
        List<Object> pics = new ArrayList<>(chars);
        pics.add(Util.str(a, "place"));
        synchronized (Store.LOCK) {
            for (Object p : pics) if (!Store.IMAGES.containsKey(String.valueOf(p))) return AutopilotTools.Out.err("No picture " + p + " in Catalog → Images (search_catalog finds them).");
        }
        return PageJobKind.ask("cover", nm, Util.obj("template", id, Keys.TITLE, Util.str(a, Keys.TITLE), "place", Util.str(a, "place"), "characters", chars), a);
    }

    private static int places(Map<String, Object> template) { return Util.list(Util.map(template.get(Keys.LAYOUT)).get("chars")).size(); }
}
