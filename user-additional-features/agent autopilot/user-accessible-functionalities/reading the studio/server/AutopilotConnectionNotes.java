package pixelstudios.addons.autopilot.reading;

import pixelstudios.addons.autopilot.dao.AutopilotData;
import pixelstudios.addons.autopilot.service.AutopilotServiceImpl;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.config.Config;
import pixelstudios.connections.UsageNotes;
import pixelstudios.connections.api.ConnectionKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * connection_notes (2026-12-27, the owner: usage notes on every connection, "so the autopilot/mcp tools can have easier
 * selection"): what each connection is good for, and what each voice of a voice model sounds like.
 */
final class AutopilotConnectionNotes {
    private AutopilotConnectionNotes() {}

    private static final String AGENTS = "ai-agents";

    /** One connection, whatever it is. */
    private record Entry(String id, String name, String kind, String where, List<Object> voices, String about, String notes) {
        String head() { return "- " + id + ": " + name + " (" + kind + ", " + where + ")"; }
    }

    static AutopilotTools.Out read(Map<String, Object> a) throws IOException {
        List<Entry> all = all();
        String kind = Util.str(a, Keys.KIND).strip(), id = Util.str(a, Keys.ID).strip();
        StringBuilder out = new StringBuilder();
        if (!id.isEmpty() || !kind.isEmpty()) {
            for (Entry e : all) if (id.isEmpty() ? e.kind().equals(kind) : e.id().equals(id)) {
                out.append(e.head()).append('\n');
                if (!e.about().isBlank()) out.append("  about: ").append(e.about()).append('\n');
                if (!e.voices().isEmpty()) out.append("  voices: ").append(String.join(", ", e.voices().stream().map(String::valueOf).toList())).append('\n');
                out.append(e.notes().isBlank() ? "  (no notes)" : e.notes().indent(2).stripTrailing()).append("\n\n");
            }
            if (out.isEmpty()) return AutopilotTools.Out.err(!id.isEmpty() ? "No connection " + id + ". Leave id out to list them."
                    : "No connections of the kind " + kind + ". The kinds: " + String.join(", ", all.stream().map(Entry::kind).distinct().toList()) + ".");
            return AutopilotTools.Out.ok(AutopilotTools.part(out.toString().strip(), a));
        }
        for (Entry e : all) out.append(e.head()).append(e.notes().isBlank() ? "" : " — " + Util.cut(e.notes().lines().findFirst().orElse(""), 140)).append('\n');
        return AutopilotTools.Out.ok(AutopilotTools.part("Give kind or id for the whole notes.\n" + out, a));
    }

    /** Models on this computer first, then sites and open APIs, then the AI providers (never their keys). */
    private static List<Entry> all() throws IOException {
        Map<String, Object> st = Util.map(AutopilotTools.api("GET", null, "state").body());
        List<Entry> out = new ArrayList<>();
        for (Map<String, Object> m : Util.maps(st.get(Keys.LOCAL_MODELS)))
            out.add(new Entry(Util.str(m, Keys.ID), Util.str(m, Keys.NAME), Util.str(m, "show_in"), "on this Mac, " + Util.str(m, Keys.ROLE), Util.list(m.get(Keys.VOICES)), Util.str(m, Keys.NOTE), Util.str(m, ConnectionKeys.USAGE_NOTES)));
        for (Map<String, Object> s : Util.maps(st.get(Keys.SITES))) if (!Util.truthy(s, Keys.LOCAL))
            out.add(new Entry(Util.str(s, Keys.ID), Util.str(s, Keys.NAME), Config.siteKind(s), "api".equals(Util.str(s, Keys.TYPE)) ? "open API" : "website, the owner opens it", List.of(), Util.str(s, Keys.NOTE), Util.str(s, ConnectionKeys.USAGE_NOTES)));
        for (Map<String, Object> p : AutopilotData.providers()) {
            Map<String, Object> notes = new LinkedHashMap<>();
            UsageNotes.addOut(notes, p.get(ConnectionKeys.USAGE_NOTES), AutopilotServiceImpl.builtInNotes(p));
            out.add(new Entry(Util.str(p, Keys.ID), Util.str(p, Keys.NAME), AGENTS, "AI provider, " + Util.str(p, Keys.PLAN), List.of(), "", Util.str(notes, ConnectionKeys.USAGE_NOTES)));
        }
        return out;
    }
}
