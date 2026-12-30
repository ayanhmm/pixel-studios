package pixelstudios.addons.localmodels.service;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * (2026-12-30) A model's own settings: "settings" in its pixel-host.json, a list of
 * {key, name, choices: [{value, name, needs_gb?}], default, help?}. The studio knows none of them: the card shows them, the
 * entry keeps what was picked ("settings": {key: value}), and its program is started with each as PS_SET_&lt;KEY&gt;.
 * "needs_gb" there (a picked choice's own, else the model's) is the free memory it wants, shown beside what is free now.
 */
public final class HostSettings {
    private HostSettings() {}

    static final String CHOICES = "choices", VALUE = "value", DEFAULT = "default", NEEDS_GB = "needs_gb", OFFERED = "own_settings";

    /** What this model offers, each with its value now. A setting written wrongly in pixel-host.json is left out. */
    static List<Map<String, Object>> of(Map<String, Object> e) {
        List<Map<String, Object>> out = new ArrayList<>();
        Map<String, Object> picked = Util.map(e.get(Keys.SETTINGS));
        for (Object o : Util.list(HostNotes.description(e).get(Keys.SETTINGS))) {
            Map<String, Object> s = new LinkedHashMap<>(Util.map(o));
            String key = Util.str(s, Keys.KEY);
            List<String> values = values(s);
            if (!key.matches("[a-z][a-z_]{0,29}") || values.isEmpty()) continue;
            String standard = values.contains(Util.str(s, DEFAULT)) ? Util.str(s, DEFAULT) : values.get(0);
            s.put(VALUE, values.contains(Util.str(picked, key)) ? Util.str(picked, key) : standard);
            out.add(s);
        }
        return out;
    }

    private static List<String> values(Map<String, Object> setting) {
        List<String> out = new ArrayList<>();
        for (Object c : Util.list(setting.get(CHOICES))) if (!Util.str(Util.map(c), VALUE).isBlank()) out.add(Util.str(Util.map(c), VALUE));
        return out;
    }

    /** Puts what the owner picked on the entry; why not, when the model offers no such setting or choice. */
    static String pick(Map<String, Object> e, Object asked) {
        if (!(asked instanceof Map<?, ?>)) return "settings is {name: choice}.";
        Map<String, Object> now = new LinkedHashMap<>(Util.map(e.get(Keys.SETTINGS)));
        List<Map<String, Object>> offered = of(e);
        for (var x : Util.map(asked).entrySet()) {
            Map<String, Object> s = offered.stream().filter(o -> Util.str(o, Keys.KEY).equals(x.getKey())).findFirst().orElse(null);
            if (s == null) return "This model has no setting “" + x.getKey() + "”.";
            if (!values(s).contains(String.valueOf(x.getValue()))) return x.getKey() + " is one of " + values(s) + ".";
            now.put(x.getKey(), String.valueOf(x.getValue()));
        }
        e.put(Keys.SETTINGS, now);
        return null;
    }

    /** The environment its program is started with. */
    static Map<String, String> environment(Map<String, Object> e) {
        Map<String, String> out = new LinkedHashMap<>();
        for (Map<String, Object> s : of(e)) out.put("PS_SET_" + Util.str(s, Keys.KEY).toUpperCase(Locale.ROOT), Util.str(s, VALUE));
        return out;
    }

    /** The free memory it wants, in GB (0: it doesn't say). */
    static double needsGb(Map<String, Object> e) {
        for (Map<String, Object> s : of(e)) for (Object c : Util.list(s.get(CHOICES))) {
            Map<String, Object> m = Util.map(c);
            if (Util.str(m, VALUE).equals(Util.str(s, VALUE)) && Util.num(m, NEEDS_GB) > 0) return Util.num(m, NEEDS_GB);
        }
        return Util.num(HostNotes.description(e), NEEDS_GB);
    }
}
