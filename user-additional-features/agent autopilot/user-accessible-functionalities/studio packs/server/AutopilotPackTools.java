package pixelstudios.addons.autopilot.packs;

import pixelstudios.addons.autopilot.tools.AutopilotContext;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.addons.autopilot.tools.PageJobKind;
import pixelstudios.addons.AddOns;
import pixelstudios.http.Response;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot: studio packs (2026-12-26). Looking through the packs is reading (the group "Reading the studio"); importing has a group of its own, Ask me at
 * first, because a pack may hold guides, creation styles and agent instructions: words later chats follow. Those come only when the call names their
 * kind, and agent instructions arrive switched off, for the owner to read and switch on. Importing is a page job: the page's own import does it.
 */
public final class AutopilotPackTools implements AddOns.Server, AutopilotTools.Part {
    /** The kinds that change what agents follow: never brought in unless the call names them. */
    static final List<String> RULES = List.of("instructions", "guides", "styles", "workflows");

    static final List<AutopilotTools.Tool> TOOLS = List.of(
        AutopilotTools.tool("list_studio_packs", "reading", AutopilotTools.schema("pack", "string", false)),
        AutopilotTools.tool("import_studio_pack", "packs",
            AutopilotTools.schema("pack", "string", true, "kinds", "array", false, "titles", "array", false)));

    @Override public List<AutopilotTools.Tool> tools() { return TOOLS; }
    @Override public String needs() { return "studio-packs"; }

    @Override public String summary(String name, Map<String, Object> a) {
        return name.equals("import_studio_pack") ? "Asked to import the studio pack " + Util.cut(Util.str(a, "pack"), 60) : "Read the studio packs";
    }

    @Override public AutopilotTools.Out run(AutopilotContext ctx, String name, Map<String, Object> a) throws IOException {
        Response r = AutopilotTools.api("GET", null, "studio-packs", "packs");
        if (r.status() != 200) return AutopilotTools.Out.err("The Studio packs add-on isn't installed. Contact the app administrator to get it.");
        List<Map<String, Object>> packs = Util.maps(Util.map(r.body()).get("packs"));
        String id = Util.str(a, "pack");
        Map<String, Object> pack = packs.stream().filter(p -> Util.str(p, Keys.ID).equals(id)).findFirst().orElse(null);
        if (name.equals("list_studio_packs") && id.isBlank()) return AutopilotTools.Out.ok(AutopilotTools.part(AutopilotTools.json(packs.stream().map(AutopilotPackTools::line).toList()), a));
        if (pack == null) return AutopilotTools.Out.err("No studio pack " + id + ". list_studio_packs shows them.");
        if (name.equals("list_studio_packs")) {
            StringBuilder t = new StringBuilder("Cards of the pack “" + Util.str(pack, Keys.NAME) + "” (kind: title):\n");
            for (Map<String, Object> it : Util.maps(pack.get("items"))) t.append("- ").append(Util.str(it, Keys.KIND)).append(": ").append(Util.str(it, Keys.TITLE)).append('\n');
            return AutopilotTools.Out.ok(AutopilotTools.part(t.toString(), a));
        }
        List<String> kinds = words(a.get("kinds")), titles = words(a.get("titles")), have = Util.maps(pack.get("items")).stream().map(it -> Util.str(it, Keys.KIND)).distinct().toList();
        for (String k : kinds) if (!have.contains(k)) return AutopilotTools.Out.err("This pack has no “" + k + "”. Its kinds: " + have + ".");
        List<Object> picks = new ArrayList<>();
        List<Map<String, Object>> items = Util.maps(pack.get("items"));
        for (int i = 0; i < items.size(); i++) {
            String k = Util.str(items.get(i), Keys.KIND), t = Util.str(items.get(i), Keys.TITLE);
            if ((kinds.isEmpty() ? !RULES.contains(k) : kinds.contains(k)) && (titles.isEmpty() || titles.stream().anyMatch(t::equalsIgnoreCase))) picks.add((long) i);
        }
        if (picks.isEmpty()) return AutopilotTools.Out.err("No card of this pack fits that. Its kinds: " + have + "; agent instructions, guides, creation styles and workflows come only when kinds names them.");
        return PageJobKind.ask("pack", Util.str(pack, Keys.NAME), Util.obj("pack", id, "picks", picks), a);
    }

    private static List<String> words(Object o) { return Util.list(o).stream().map(x -> String.valueOf(x).strip()).filter(x -> !x.isEmpty()).toList(); }

    private static Map<String, Object> line(Map<String, Object> p) {
        Map<String, Object> counts = new LinkedHashMap<>();
        for (Map<String, Object> it : Util.maps(p.get("items"))) counts.merge(Util.str(it, Keys.KIND), 1L, (x, y) -> (Long) x + (Long) y);
        return Util.obj(Keys.ID, Util.str(p, Keys.ID), Keys.NAME, Util.str(p, Keys.NAME), Keys.DESCRIPTION, Util.str(p, Keys.DESCRIPTION), "by", Util.str(p, "by"), "cards", counts);
    }
}
