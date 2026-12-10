package pixelstudios.addons.drawingdesk.service;

import java.util.List;
import java.util.Map;

/** The house rig a put-together character is built on. */
final class CharacterRig {
    private CharacterRig() {}

    /** A character on the house rig, as the desk saves one: the layers as movable parts, each turning at its joint. */
    static String character(Map<String, StringBuilder> by, List<String> order, boolean jointed, String uid) {
        java.util.function.Function<String, String> in = k -> by.containsKey(k) ? by.get(k).toString() : "";
        StringBuilder o = new StringBuilder();
        if (jointed) o.append("<defs>")
                .append("<clipPath id=\"").append(uid).append("-up\"><rect x=\"-500\" y=\"-500\" width=\"1200\" height=\"716\"/></clipPath>")   // above y 216
                .append("<clipPath id=\"").append(uid).append("-lo\"><rect x=\"-500\" y=\"205\" width=\"1200\" height=\"1200\"/></clipPath>")   // below y 205
                .append("<clipPath id=\"").append(uid).append("-th\"><rect x=\"-500\" y=\"-500\" width=\"1200\" height=\"822\"/></clipPath>")   // above y 322
                .append("<clipPath id=\"").append(uid).append("-sh\"><rect x=\"-500\" y=\"311\" width=\"1200\" height=\"1200\"/></clipPath>")   // below y 311
                .append("</defs>");
        java.util.Set<String> head = new java.util.LinkedHashSet<>();
        for (String k : order) if (!List.of("hair-back", "leg-l", "leg-r", "body", "arm-l", "held-l", "arm-r", "held", "head").contains(k)) head.add(k);
        for (String k : order) {
            if (!by.containsKey(k) && !k.equals("head")) continue;
            switch (k) {
                case "hair-back", "body" -> o.append("<g>").append(in.apply(k)).append("</g>");
                case "leg-l", "leg-r" -> {
                    String x = k.endsWith("l") ? "89" : "111";
                    if (!jointed) o.append("<g id=\"ps-").append(k).append("\" data-pivot=\"").append(x).append(" 252\">").append(in.apply(k)).append("</g>");
                    else o.append("<g id=\"ps-").append(k).append("\" data-pivot=\"").append(x).append(" 252\"><g clip-path=\"url(#").append(uid).append("-th)\">").append(in.apply(k)).append("</g>")
                          .append("<g id=\"ps-shin-").append(k.substring(4)).append("\" data-pivot=\"").append(x).append(" 316\"><g clip-path=\"url(#").append(uid).append("-sh)\">").append(in.apply(k)).append("</g></g></g>");
                }
                case "arm-l", "arm-r" -> {
                    String side = k.substring(4), x = side.equals("l") ? "54.5" : "145.5", held = side.equals("l") ? "held-l" : "held";
                    String heldG = by.containsKey(held) ? "<g id=\"ps-" + held + "\" data-pivot=\"" + x + " 256\">" + in.apply(held) + "</g>" : "";
                    if (!jointed) o.append("<g id=\"ps-").append(k).append("\" data-pivot=\"").append(x).append(" 162\">").append(in.apply(k)).append(heldG).append("</g>");
                    else o.append("<g id=\"ps-").append(k).append("\" data-pivot=\"").append(x).append(" 162\"><g clip-path=\"url(#").append(uid).append("-up)\">").append(in.apply(k)).append("</g>")
                          .append("<g id=\"ps-forearm-").append(side).append("\" data-pivot=\"").append(x).append(" 210\"><g clip-path=\"url(#").append(uid).append("-lo)\">").append(in.apply(k)).append("</g>").append(heldG).append("</g></g>");
                }
                case "held", "held-l" -> { if (!by.containsKey(k.equals("held") ? "arm-r" : "arm-l")) o.append("<g id=\"ps-").append(k).append("\" data-pivot=\"").append(k.equals("held") ? "145.5" : "54.5").append(" 256\">").append(in.apply(k)).append("</g>"); }
                case "head" -> {
                    o.append("<g id=\"ps-head\" data-pivot=\"100 146\">").append(in.apply("head"));
                    java.util.Set<String> seenAspect = new java.util.HashSet<>();
                    for (String f : head) {
                        if (!by.containsKey(f)) continue;
                        if (f.equals("face")) { o.append("<g>").append(in.apply(f)).append("</g>"); continue; }
                        String aspect = f.contains("-") && !f.startsWith("mouth-") ? f.substring(0, f.lastIndexOf('-')) : f;
                        boolean hidden = f.equals("mouth-open") || (!f.equals(aspect) && !seenAspect.add(aspect));
                        String pv = f.startsWith("mouth") ? "100 120" : f.startsWith("eye") ? "100 95" : "100 80";
                        o.append("<g id=\"ps-").append(f).append("\" data-pivot=\"").append(pv).append("\"").append(hidden ? " style=\"opacity:0\"" : "").append(">").append(in.apply(f)).append("</g>");
                    }
                    o.append("</g>");
                }
                default -> { /* face layers are drawn inside the head */ }
            }
        }
        return o.toString();
    }
}
