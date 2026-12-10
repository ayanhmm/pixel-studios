package pixelstudios.addons.drawingdesk.service;

import java.util.ArrayList;
import java.util.List;

/** The layers inside a ready-made shape's SVG. */
final class SvgLayers {
    private SvgLayers() {}

    /** The top-level groups of an SVG that say their layer: [[layer, inner markup]] (nested groups kept whole). */
    static List<String[]> layersOf(String svg) {
        List<String[]> out = new ArrayList<>();
        int i = 0;
        while (true) {
            int at = svg.indexOf("data-desk-layer=\"", i);
            if (at < 0) break;
            int open = svg.lastIndexOf("<g", at), endTag = svg.indexOf('>', at);
            String layer = svg.substring(at + 17, svg.indexOf('"', at + 17));
            int depth = 1, k = endTag + 1;
            while (depth > 0 && k < svg.length()) {
                int o = svg.indexOf("<g", k), c = svg.indexOf("</g>", k);
                if (c < 0) break;
                if (o >= 0 && o < c && (svg.charAt(o + 2) == ' ' || svg.charAt(o + 2) == '>')) { depth++; k = o + 2; } else { depth--; k = c + 4; }
            }
            if (open < 0 || depth != 0) break;
            out.add(new String[] { layer, svg.substring(endTag + 1, k - 4) });
            i = k;
        }
        return out;
    }
}
