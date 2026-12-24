package pixelstudios.catalog;

import pixelstudios.util.Util;
import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * Whether an SVG drawing would come out as a black shape (2026-12-24, found in Auto-pilot's videos: a guru drawn with
 * cls-4="#1a1a1a" where fill="#1a1a1a" was meant is one solid black blob in every scene). SVG fills a shape that names no
 * colour with black, and a browser says nothing about it, so the drawing is read here: its shapes, the colour each one has of
 * its own, from its class or from a group round it, and any colour written in an attribute SVG doesn't know.
 */
public final class DrawingCheck {
    private DrawingCheck() {}

    /** What was found: shapes drawn, those with no colour (drawn black), one unknown attribute that holds a colour ("" none), why it can't be read ("" it can). */
    public record Found(int shapes, int uncoloured, String oddAttribute, String unreadable) {
        /** Colours were written where SVG doesn't read them, and shapes are black because of it. */
        public boolean lostColours() { return !oddAttribute.isEmpty() && uncoloured > 0; }
        /** More than half of at least four shapes have no colour. */
        public boolean mostlyBlack() { return shapes >= 4 && uncoloured * 2 > shapes; }
    }

    /** What is wrong with it in plain words, or "": for a picture that must have colours (a character, a rigged drawing, one a model drew). */
    public static String problem(Found f) {
        if (f == null) return "";
        if (!f.unreadable().isEmpty()) return "it isn't valid SVG (" + f.unreadable() + "), so scenes can't show it";
        if (f.lostColours()) return "it comes out as a black shape: " + f.uncoloured() + " of its " + f.shapes() + " shapes have no colour, and a colour is written where SVG doesn't read it (" + f.oddAttribute() + "; it must be fill=\"…\")";
        return f.mostlyBlack() ? "it comes out as a black shape: " + f.uncoloured() + " of its " + f.shapes() + " shapes have no colour (no fill of their own, from a class or from a group round them)" : "";
    }

    static final Set<String> SHAPES = Set.of("path", "rect", "circle", "ellipse", "polygon", "text");
    /** What is inside these isn't drawn where it stands. */
    static final Set<String> NOT_DRAWN = Set.of("defs", "clippath", "mask", "symbol", "pattern", "marker", "filter", "lineargradient", "radialgradient", "style", "title", "desc", "metadata");
    private static final Pattern COLOUR = Pattern.compile("(?i)#[0-9a-f]{3,8}|rgba?\\(.*\\)|hsla?\\(.*\\)");
    private static final Pattern OWN_COLOUR = Pattern.compile("(?i)(^|[;\\s])(fill|stroke)\\s*:");
    private static final Set<String> COLOUR_ATTRIBUTES = Set.of("fill", "stroke", "color", "stop-color", "flood-color", "lighting-color", "style", "class", "from", "to", "by", "values", "id");

    private static final Map<Path, Object[]> READ = new ConcurrentHashMap<>();   // a file → {its time of change, what was found}

    /** A saved drawing, read once until it changes; null when it can't be read from the disk. */
    public static Found of(Path svg) {
        try {
            long at = Files.getLastModifiedTime(svg).toMillis();
            Object[] had = READ.get(svg);
            if (had != null && (Long) had[0] == at) return (Found) had[1];
            Found f = of(Files.readString(svg));
            READ.put(svg, new Object[] {at, f});
            return f;
        } catch (IOException e) { return null; }
    }

    public static Found of(String svg) {
        String css = String.join(" ", Pattern.compile("(?is)<style[^>]*>(.*?)</style>").matcher(svg).results().map(m -> m.group(1)).toList());
        int shapes = 0, black = 0, hidden = 0;
        String odd = "";
        Deque<Boolean> coloured = new ArrayDeque<>(List.of(false));
        try {
            XMLInputFactory xf = XMLInputFactory.newInstance();
            xf.setProperty(XMLInputFactory.SUPPORT_DTD, false);
            xf.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
            xf.setProperty(XMLInputFactory.IS_NAMESPACE_AWARE, false);
            XMLStreamReader x = xf.createXMLStreamReader(new StringReader(svg));
            while (x.hasNext()) {
                int what = x.next();
                if (what == XMLStreamConstants.END_ELEMENT) {
                    coloured.pop();
                    if (NOT_DRAWN.contains(x.getLocalName().toLowerCase(java.util.Locale.ROOT))) hidden--;
                }
                if (what != XMLStreamConstants.START_ELEMENT) continue;
                String tag = x.getLocalName().toLowerCase(java.util.Locale.ROOT);
                boolean own = named(css, tag);
                for (int i = 0; i < x.getAttributeCount(); i++) {
                    String k = x.getAttributeLocalName(i), v = x.getAttributeValue(i).strip();
                    if ((k.equals("fill") || k.equals("stroke")) && !v.isEmpty()) own = true;
                    else if (k.equals("style") && OWN_COLOUR.matcher(v).find()) own = true;
                    else if (k.equals("class")) for (String c : v.split("\\s+")) { if (!c.isEmpty() && css.contains("." + c)) own = true; }
                    else if (k.equals("id") && !v.isEmpty() && css.contains("#" + v)) own = true;
                    else if (hidden == 0 && odd.isEmpty() && (tag.equals("g") || SHAPES.contains(tag)) && !COLOUR_ATTRIBUTES.contains(k) && !k.contains(":") && COLOUR.matcher(v).matches()) odd = k + "=\"" + Util.cut(v, 40) + "\"";
                }
                boolean has = own || coloured.peek();
                coloured.push(has);
                if (NOT_DRAWN.contains(tag)) hidden++;
                else if (hidden == 0 && SHAPES.contains(tag)) { shapes++; if (!has) black++; }
            }
        } catch (XMLStreamException e) {
            String why = String.valueOf(e.getMessage()).replaceAll("(?s)^.*Message: ", "").strip();
            return new Found(shapes, black, odd, Util.cut(why, 200));
        }
        return new Found(shapes, black, odd, "");
    }

    /** Whether the drawing's own style sheet colours every tag of this name. */
    private static boolean named(String css, String tag) {
        return !css.isEmpty() && Pattern.compile("(?is)(^|[},\\s])(" + tag + "|\\*)\\s*(,[^{}]*)?\\{[^}]*(fill|stroke)\\s*:").matcher(css).find();
    }
}
