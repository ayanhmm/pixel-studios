package pixelstudios.addons.drawingdesk.service;

import pixelstudios.util.Util;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The colours of a ready-made piece (2026-12-24, found in Auto-pilot's real runs): a map {"#old": "#new"} or a list of
 * "#old>#new" (easier for a model to write); anything else is said, not quietly left out. And one skin colour for a whole
 * character: every pack draws skin in the same two tones, so face, body, arms and legs change together.
 */
final class ShapeColors {
    private ShapeColors() {}

    static final String SAY = "colors is a list of \"#old>#new\" (or {\"#old\": \"#new\"}), each colour like #a1b2c3.";
    /** The two tones every pack draws skin in: the skin and its shade. */
    static final String SKIN = "#e3ad78", SHADE = "#c99567";

    static boolean isColour(String s) { return s.matches("#([0-9a-fA-F]{3}|[0-9a-fA-F]{6})"); }

    /** The colours as {old: new}; null when they can't be read. */
    static Map<String, Object> read(Object v) {
        Map<String, Object> m = new LinkedHashMap<>();
        if (v == null || v instanceof String s && s.isBlank()) return m;
        if (v instanceof Map<?, ?>) m.putAll(Util.map(v));
        else for (Object o : v instanceof List<?> l ? l : List.of(v)) {
            String[] two = String.valueOf(o).split("\\s*(->|=>|>|:|=)\\s*");
            if (two.length != 2) return null;
            m.put(two[0].strip(), two[1].strip());
        }
        for (var e : m.entrySet()) if (!isColour(e.getKey()) || !isColour(String.valueOf(e.getValue()))) return null;
        return m;
    }

    static String recolour(String svg, Map<String, Object> colors) {
        // all at once, so a colour just put in isn't changed again by the next pair
        String out = svg;
        int i = 0;
        for (String from : colors.keySet()) out = out.replaceAll("(?i)" + Pattern.quote(from) + "(?![0-9a-fA-F])", "@@" + (i++) + "@@");
        i = 0;
        for (Object to : colors.values()) out = out.replace("@@" + (i++) + "@@", String.valueOf(to));
        return out;
    }

    static String skin(String svg, String skin) {
        if (skin.isEmpty()) return svg;
        return recolour(svg, Util.obj(SKIN, skin, SHADE, darker(skin)));
    }

    /** A colour a little darker, for the shade. */
    static String darker(String c) {
        String h = c.length() == 4 ? "" + c.charAt(1) + c.charAt(1) + c.charAt(2) + c.charAt(2) + c.charAt(3) + c.charAt(3) : c.substring(1);
        StringBuilder b = new StringBuilder("#");
        for (int i = 0; i < 6; i += 2) b.append(String.format("%02x", Math.round(Integer.parseInt(h.substring(i, i + 2), 16) * 0.86)));
        return b.toString();
    }
}
