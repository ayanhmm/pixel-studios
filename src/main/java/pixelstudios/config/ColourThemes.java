package pixelstudios.config;

import pixelstudios.util.Keys;
import pixelstudios.util.Log;
import pixelstudios.util.Util;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * (2027-01-02, the owner: the page's lists "in config files") The ready colour themes of Site Settings → Appearance → Colours,
 * {@code configs/lists/colour-themes.json}. Only the page uses them (settings/colour-themes.js), which leaves a wrong one out;
 * the server checks the list at start and names what is wrong in the log, and the unit tests fail on it ({@code ColourThemesTest}).
 * Default isn't in the list: it has no colours, and the studio looks as it always did.
 */
public final class ColourThemes {
    private ColourThemes() {}

    public static final String LIST = "colour-themes";
    static final List<String> SIDES = List.of("dark", "light"), THREE = List.of("main", "bg", "text"), MEANING = List.of("ok", "warn", "bad");
    private static final String HEX = "#[0-9a-fA-F]{6}";

    /** Says at start what is wrong with the list, one line each (nothing when it is whole). */
    public static void logProblems() {
        for (String p : problems(Lists.get(LIST))) Log.warn("Colour themes (configs/lists/colour-themes.json): " + p + "; left out");
    }

    /** Everything wrong with the list as read, one line each. */
    public static List<String> problems(Map<String, Object> all) {
        List<String> out = new ArrayList<>();
        Set<String> ids = new HashSet<>(Set.of("default"));
        for (Object o : Util.list(all.get("themes"))) {
            Map<String, Object> t = o instanceof Map<?, ?> ? Util.map(o) : Map.of();
            String id = Util.str(t, Keys.ID), at = "themes: \"" + id + "\" ";
            if (!id.matches("[a-z0-9-]{1,40}") || !ids.add(id)) { out.add(at + "needs an id of small letters, numbers and dashes that no other theme (or Default) has"); continue; }
            if (Util.str(t, Keys.NAME).isBlank()) out.add(at + "has no name");
            for (String side : SIDES) for (String c : THREE)
                if (!(t.get(side) instanceof Map<?, ?> m) || !(m.get(c) instanceof String v) || !v.matches(HEX)) out.add(at + side + "." + c + " must be a colour as #rrggbb");
        }
        for (String side : SIDES) for (String c : MEANING)
            if (!(all.get("meaning") instanceof Map<?, ?> m) || !(m.get(side) instanceof Map<?, ?> s) || !(s.get(c) instanceof String v) || !v.matches(HEX))
                out.add("meaning." + side + "." + c + " must be a colour as #rrggbb");
        return out;
    }
}
