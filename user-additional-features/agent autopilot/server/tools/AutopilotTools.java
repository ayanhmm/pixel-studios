package pixelstudios.addons.autopilot.tools;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.api.ChatPause;
import static pixelstudios.addons.autopilot.tools.AutopilotRouteTools.*;
import static pixelstudios.addons.autopilot.tools.AutopilotToolOffering.*;
import pixelstudios.util.Keys;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.addons.AddOns;
import pixelstudios.web.RequestExecutor;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot's tools (2026-12-08): a small, fixed list, not "call any route". Each runs through the studio's own API
 * (RequestExecutor.call), so it is checked and saved exactly as the page's own request is. Tools are grouped; the owner sets each
 * group (or one tool) to allowed, ask or never on the Auto-pilot page. A tool set to never isn't offered to the model at all.
 *
 * <p>(2026-12-09, owner) Each group's tools live in a folder of their own, under this add-on's
 * {@code user-accessible-functionalities/} (like the open APIs' functionalities): a folder's server class is a {@link Part}.
 * A group whose folder isn't there has no tools, and the Permissions tab says to contact the app administrator.
 * What every group needs (the shared helpers below; the chat's context is {@link AutopilotContext}) stays in this package.
 */
public final class AutopilotTools {
    private AutopilotTools() {}

    /** One group of tools: its own folder under user-accessible-functionalities/ (its server class implements this). */
    public interface Part {
        /** Its tools (each names one of the groups in {@code api.ToolGroup}). */
        List<Tool> tools();
        /** Runs one of its tools. */
        Out run(AutopilotContext ctx, String name, Map<String, Object> a) throws IOException;
        /** A one-line description of a call for the chat ("Opened video r-1a2b3c"), or null for the tool's name. */
        default String summary(String name, Map<String, Object> a) { return null; }
        /** The id of the add-on all its tools work through (they aren't offered without it), or null. Route tools say it by their route instead. */
        default String needs() { return null; }
    }

    public record Tool(String name, String group, String description, Map<String, Object> schema) {}

    /**
     * (2026-12-09) A tool that is one studio route, as the page calls it: {@code path} may hold {arg} parts (filled from the
     * call, checked as ids) and end in {@code ?a,b} (query values from the call); every other argument is the body, with
     * {@code fields} (an object) as its base. {@code label} is the chat's one-line summary; {@code made} (a kind, or null)
     * records what it made or changed in "Made or changed".
     */
    public record RouteTool(Tool tool, String method, String path, String label, String made) {}

    /** A group's folder whose tools are all routes: list them and the rest is done here. */
    public abstract static class RoutePart implements Part, AddOns.Server {
        public abstract List<RouteTool> routes();
        @Override public List<Tool> tools() { return routes().stream().map(RouteTool::tool).toList(); }
        private RouteTool find(String name) { for (RouteTool r : routes()) if (r.tool().name().equals(name)) return r; return null; }
        @Override public String summary(String name, Map<String, Object> a) {
            RouteTool r = find(name);
            if (r == null) return null;
            for (String k : List.of("name", "title", "video_id", "image_id", "template_id", "project_id", "id", "query", "q", "names", "pack")) if (!Util.str(a, k).isBlank()) return r.label() + " " + Util.cut(Util.str(a, k), 60);
            return r.label();
        }
        @Override public Out run(AutopilotContext ctx, String name, Map<String, Object> a) throws IOException {
            RouteTool r = find(name);
            if (r == null) return Out.err("No tool " + name);
            String first = guideFirst(ctx, r, a);
            if (first != null) return Out.err(first);
            if (name.equals("change_scene")) {   // (2026-12-15) a name or Catalog id in images becomes the video's card id
                String cards = AutopilotCardIds.mapScenePictures(Util.str(a, Keys.VIDEO_ID).strip(), a);
                if (cards != null) return Out.err(cards);
            }
            String lacking = detailsProblem(name, a);
            if (lacking == null) lacking = AutopilotRouteTools.drawingProblem(name, a);   // (2026-12-24) black shapes, no movable parts
            if (lacking != null) return Out.err(lacking);
            Out out = AutopilotRouteTools.route(r, a);
            return out.made() == null || !NEW_ITEM.contains(name) || !Util.str(a, Keys.IMAGE_ID).isBlank() ? out : saveDetails(out, a);
        }
    }

    /** Shorthand for a route tool: name, group, label, description, method, path, then schema(…) triples. */
    public static RouteTool rt(String name, String group, String label, String description, String method, String path, String made, Object... props) {
        return new RouteTool(new Tool(name, group, description, schema(props)), method, path, label, made);
    }

    /** An argument that is a JSON object (or list) the model fills in from the guide. */
    static final String OBJ = "object";

    /** The type of a list whose items are objects with these fields (each as schema(…) takes it). */
    public static Map<String, Object> listOf(Object... fields) { return Util.obj(Keys.TYPE, "array", Keys.ITEMS, schema(fields)); }

    public static Map<String, Object> schema(Object... props) {   // name, type, description, required(bool) …
        Map<String, Object> p = new LinkedHashMap<>();
        List<Object> req = new ArrayList<>();
        for (int i = 0; i + 3 < props.length + 1; i += 4) {
            // (2026-12-24, found in a real run: told only "a list", a free model glued a piece's fields into one text) an
            // argument's type can be its whole schema (listOf), so a model sees each field of what it fills in
            if ("objects".equals(props[i + 1])) { p.put((String) props[i], Util.obj(Keys.TYPE, "array", Keys.DESCRIPTION, props[i + 2], Keys.ITEMS, Util.obj(Keys.TYPE, "object"))); if (Boolean.TRUE.equals(props[i + 3])) req.add(props[i]); continue; }   // (2026-12-26) a list of objects: a model told "strings" sent the 3D scene's cast as text
            String type = props[i + 1] instanceof Map<?, ?> m ? Util.str(Util.map(m), Keys.TYPE) : (String) props[i + 1];
            Map<String, Object> d = Util.obj(Keys.TYPE, type, Keys.DESCRIPTION, props[i + 2]);
            if (props[i + 1] instanceof Map<?, ?> m) { d.putAll(Util.map(m)); p.put((String) props[i], d); if (Boolean.TRUE.equals(props[i + 3])) req.add(props[i]); continue; }
            // (2026-12-09) a list described as "[{…}]" holds objects (compose_from_shapes' pieces), else strings
            if (type.equals("array")) d.put(Keys.ITEMS, Util.obj(Keys.TYPE, String.valueOf(props[i + 2]).startsWith("[{") ? "object" : "string"));
            p.put((String) props[i], d);
            if (Boolean.TRUE.equals(props[i + 3])) req.add(props[i]);
        }
        return Util.obj(Keys.TYPE, "object", AutopilotKeys.PROPERTIES, p, AutopilotKeys.REQUIRED, req);
    }

    // ------------------------------------------------------------ running
    /** What a tool gives back: text for the model, and what the chat records (made: something created/changed, page_job: work for an open page). */
    public record Out(String text, boolean error, Map<String, Object> made, Map<String, Object> pageJob) {
        public static Out ok(String t) { return new Out(t, false, null, null); }
        public static Out err(String t) { return new Out(t, true, null, null); }
    }

    /** The studio's own route, as the page calls it. */
    public static Response api(String method, Map<String, Object> body, String... parts) throws IOException {
        return api(method, body, Map.of(), parts);
    }
    /** With a query (?wait=1, ?q=…), as the page sends it (2026-12-09). */
    public static Response api(String method, Map<String, Object> body, Map<String, String> query, String... parts) throws IOException {
        return RequestExecutor.call(new Request(method, List.of(parts), body == null ? new LinkedHashMap<>() : body, new byte[0], null, "", query, false));
    }

    static final int PART = 12_000;   // a tool's answer is cut into parts of this many characters

    public static String part(String text, Map<String, Object> a) {
        int n = Math.max(1, (int) Util.num(a, Keys.PART)), parts = Math.max(1, (text.length() + PART - 1) / PART);
        if (n > parts) return "There are only " + parts + " part(s).";
        String s = text.substring((n - 1) * PART, Math.min(text.length(), n * PART));
        return parts == 1 ? s : s + "\n\n[part " + n + " of " + parts + (n < parts ? ": ask for part " + (n + 1) + " for more" : "") + "]";
    }

    public static String json(Object o) { return Json.write(o); }

    public static String bad(Response r) {
        String error = Util.str(Util.map(r.body()), Keys.ERROR);
        // (2026-12-15) add-ons stay independent: a tool for a part of the studio whose add-on isn't installed finds no route there
        if (r.status() == 404 && error.startsWith("No route ")) return "That part of the studio isn't installed here (its add-on is missing), so this tool can't work: tell the owner to contact the app administrator.";
        return "The studio said (" + r.status() + "): " + error;
    }

    public static Out run(AutopilotContext ctx, String name, Map<String, Object> a) {
        try {
            if (a.containsKey(AutopilotKeys._UNREADABLE)) return Out.err("Your arguments weren't readable JSON. Send them again as a JSON object.");
            if (name.equals(LOAD.name())) return loadTools(ctx, a);
            if (name.equals(FINISH.name())) return ctx.finishStep(a);   // (2026-12-19) a workflow's step hands over its output
            if (name.equals(NEXT_LINE.name())) return ctx.nextLine(a);   // (2026-12-27) a step that reads line by line
            Part p = partOf(name);
            return p == null ? Out.err("No tool " + name) : p.run(ctx, name, a);
        } catch (ChatPause pause) {
            throw pause;   // (review 2026-12-11 #2) the chat waits for the owner (a paid model's yes, a cap): not a failed tool
        } catch (IOException | RuntimeException e) {
            return Out.err("It failed: " + e.getMessage());
        }
    }

}
