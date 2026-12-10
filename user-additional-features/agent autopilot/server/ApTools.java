package pixelstudios.addons.autopilot;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.util.Keys;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.addons.autopilot.tools.ApRouteTools;
import pixelstudios.addons.AddOns;
import pixelstudios.web.RequestExecutor;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import static pixelstudios.addons.autopilot.ApChat.*;
import static pixelstudios.addons.autopilot.tools.ApRouteTools.*;
import static pixelstudios.addons.autopilot.tools.ApToolOffering.*;
import static pixelstudios.addons.autopilot.tools.ApResources.*;
import static pixelstudios.addons.autopilot.tools.ApDocFixes.*;
import static pixelstudios.addons.autopilot.chat.ApOwnerActions.*;
import static pixelstudios.addons.autopilot.chat.ApPrompt.*;
import static pixelstudios.addons.autopilot.chat.ApWriteDocument.*;
import static pixelstudios.addons.autopilot.chat.ApSpending.*;
import static pixelstudios.addons.autopilot.chat.ApTurn.*;
import static pixelstudios.addons.autopilot.chat.ApPageJobs.*;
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
 * <p>(2026-12-09, Ayan) Each group's tools live in a folder of their own, under this add-on's
 * {@code user-accessible-functionalities/} (like the open APIs' functionalities): a folder's server class is a {@link Part}.
 * A group whose folder isn't there has no tools, and the Permissions tab says to contact the app administrator.
 * What every group needs (the shared helpers below, the chat's context) stays here.
 */
public final class ApTools {
    private ApTools() {}

    /** One group of tools: its own folder under user-accessible-functionalities/ (its server class implements this). */
    public interface Part {
        /** Its tools (each names one of the groups below). */
        List<Tool> tools();
        /** Runs one of its tools. */
        Out run(ApChat.Ctx ctx, String name, Map<String, Object> a) throws IOException;
        /** A one-line description of a call for the chat ("Opened video r-1a2b3c"), or null for the tool's name. */
        default String summary(String name, Map<String, Object> a) { return null; }
    }

    /** Every group Auto-pilot knows, in the Permissions tab's order: id → {name, default, what it lets Auto-pilot do}.
     *  Ayan: create and edit freely, ask before building and deleting; publishing, drawing and settings never. */
    public record Group(String id, String name, String mode, String what) {}
    public static final List<Group> GROUPS = List.of(
        new Group("reading", "Reading the studio", "allowed", "Look at your projects, videos and the Catalog, and how a build is going. Changes nothing."),
        new Group("guides", "Reading the guides", "allowed", "Read the guides for AI agents and your own how-to guides, or ask a reading model a question about them. Changes nothing."),
        new Group("pictures", "Looking at pictures and videos", "allowed", "Show a Catalog picture, or a moment of a built video, to a model that can see, to check what's in it. Changes nothing; uses a model that sees."),
        new Group("drafting", "Writing and checking video documents", "allowed", "Have the writing model write a video document (a draft, kept in the chat), and check it against a project or video. Nothing is made yet."),
        new Group("creating", "Creating and changing videos and projects", "allowed", "Make new videos and projects from drafts, and import a draft into an existing video. This chat's Revert puts them back."),
        new Group("scenes", "Scenes and video settings", "allowed", "Change a video's settings and its scenes (words, length, order, copies), captions, thumbnails, and a project's settings."),
        new Group("images", "Pictures and cards", "allowed", "Rename, tag and tidy Catalog pictures, take a background off, find open-licence pictures and save them, and set the characters, places and things (cards) of videos and projects, with Generate prompts."),
        new Group("drawing", "Drawing pictures", "allowed", "Draw pictures as SVG (characters with movable parts, places, things), change or crop a drawing, and add variants, with the drawing desk's ready-made shapes."),
        new Group("templates", "Templates and blocks", "allowed", "Make and change your own templates and blocks: their parts, cast, what they need, notes, sound effects, elements and tags."),
        new Group("movements", "Movements and movable parts", "allowed", "Make and change movements and movable aspects, and set how a rigged picture moves."),
        new Group("voices", "Voices and the voice studio", "allowed", "Make scene voices on your voice model on this Mac, extra voice pieces, voice effects and voices saved to the Catalog, and voice cards. Uses your Mac's time."),
        new Group("sounds", "Sounds and music", "allowed", "Find open-licence sounds and music and save them, set a video's music and a project's sounds, and sound effects on scenes and templates."),
        new Group("film", "Film editor", "allowed", "Read and change a video's edit (tracks, cuts, overlays), render it, save versions, and the film editor's own projects. Uses your Mac's time."),
        new Group("watermarks", "Watermarks", "allowed", "Make text watermarks and folders, and place watermarks on projects, videos and scenes."),
        new Group("characters3d", "3D characters", "allowed", "Build 3D characters from the builder's parts and save them (an Auto-pilot page saves the model; the studio opens one itself if none is open)."),
        new Group("props3d", "3D props and movements", "allowed", "Make 3D props from recipes or shapes, keep prop recipes, and make or import 3D movements (an Auto-pilot page builds them)."),
        new Group("look3d", "Looking at 3D objects", "allowed", "Look at a 3D prop or character from several sides; the picture shows in the chat. It only reads."),
        new Group("reviews", "Reviews", "allowed", "Read the owner's review comments on a video (pinned to a time on it or on a scene) and mark the ones it fixed as picked by the agent, with a note. Only the owner resolves them."),
        new Group("ideas", "Ideas", "allowed", "Add and change ideas on the Idea Board, and make a script-only video from one."),
        new Group("building", "Building videos", "ask", "Make a video's scenes on this Mac (voices, generated cards) and compile it, and save copies of a built video. Uses your Mac's time; an Auto-pilot page does it (the studio opens one itself if none is open)."),
        new Group("localmodels", "Models on this Mac", "ask", "Start, stop and check the voice, picture and render models on this Mac. Uses its memory."),
        new Group("instructions", "Changing your instructions, styles and guides", "ask", "Add or change your User's instructions, a project's instructions, Creation style cards and your own guides: what every agent follows. Ask me keeps a file or page from changing your rules."),
        new Group("deleting", "Deleting (to Recently deleted)", "ask", "Move things to Recently deleted, where they can be restored: videos, scenes, pictures, templates, watermarks, movements, ideas and the rest."),
        new Group("publishing", "Publishing to Instagram and YouTube", "never", "Set captions and details, post or schedule videos to your linked accounts, and read their numbers."),
        new Group("settings", "Settings, sign-ins and backups", "never", "Change the studio's settings, sign-ins, accounts, connections, add-ons and backups."));
    public static final Map<String, String> GROUP_DEFAULTS = new LinkedHashMap<>();
    static { for (Group g : GROUPS) GROUP_DEFAULTS.put(g.id(), g.mode()); }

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
            for (String k : List.of("name", "title", "video_id", "image_id", "template_id", "project_id", "id", "query", "q")) if (!U.str(a, k).isBlank()) return r.label() + " " + U.cut(U.str(a, k), 60);
            return r.label();
        }
        @Override public Out run(ApChat.Ctx ctx, String name, Map<String, Object> a) throws IOException {
            RouteTool r = find(name);
            if (r == null) return Out.err("No tool " + name);
            String first = guideFirst(ctx, r, a);
            if (first != null) return Out.err(first);
            String lacking = detailsProblem(name, a);
            if (lacking != null) return Out.err(lacking);
            Out out = ApRouteTools.route(r, a);
            return out.made() == null || !NEW_ITEM.contains(name) || !U.str(a, Keys.IMAGE_ID).isBlank() ? out : saveDetails(out, a);
        }
    }

    /** Shorthand for a route tool: name, group, label, description, method, path, then schema(…) triples. */
    public static RouteTool rt(String name, String group, String label, String description, String method, String path, String made, Object... props) {
        return new RouteTool(new Tool(name, group, description, schema(props)), method, path, label, made);
    }

    /** An argument that is a JSON object (or list) the model fills in from the guide. */
    static final String OBJ = "object";

    public static Map<String, Object> schema(Object... props) {   // name, type, description, required(bool) …
        Map<String, Object> p = new LinkedHashMap<>();
        List<Object> req = new ArrayList<>();
        for (int i = 0; i + 3 < props.length + 1; i += 4) {
            String type = (String) props[i + 1];
            Map<String, Object> d = U.obj(Keys.TYPE, type, Keys.DESCRIPTION, props[i + 2]);
            // (2026-12-09) a list described as "[{…}]" holds objects (compose_from_shapes' pieces), else strings
            if (type.equals("array")) d.put(Keys.ITEMS, U.obj(Keys.TYPE, String.valueOf(props[i + 2]).startsWith("[{") ? "object" : "string"));
            p.put((String) props[i], d);
            if (Boolean.TRUE.equals(props[i + 3])) req.add(props[i]);
        }
        return U.obj(Keys.TYPE, "object", AutopilotKeys.PROPERTIES, p, AutopilotKeys.REQUIRED, req);
    }

    // ------------------------------------------------------------ running
    /** What a tool gives back: text for the model, and what the chat records (made: something created/changed, page_job: work for an open page). */
    public record Out(String text, boolean error, Map<String, Object> made, Map<String, Object> pageJob) {
        public static Out ok(String t) { return new Out(t, false, null, null); }
        public static Out err(String t) { return new Out(t, true, null, null); }
    }

    /** The studio's own route, as the page calls it. */
    public static Resp api(String method, Map<String, Object> body, String... parts) throws IOException {
        return api(method, body, Map.of(), parts);
    }
    /** With a query (?wait=1, ?q=…), as the page sends it (2026-12-09). */
    public static Resp api(String method, Map<String, Object> body, Map<String, String> query, String... parts) throws IOException {
        return RequestExecutor.call(new Req(method, List.of(parts), body == null ? new LinkedHashMap<>() : body, new byte[0], null, "", query, false));
    }

    static final int PART = 12_000;   // a tool's answer is cut into parts of this many characters

    public static String part(String text, Map<String, Object> a) {
        int n = Math.max(1, (int) U.num(a, Keys.PART)), parts = Math.max(1, (text.length() + PART - 1) / PART);
        if (n > parts) return "There are only " + parts + " part(s).";
        String s = text.substring((n - 1) * PART, Math.min(text.length(), n * PART));
        return parts == 1 ? s : s + "\n\n[part " + n + " of " + parts + (n < parts ? ": ask for part " + (n + 1) + " for more" : "") + "]";
    }

    public static String json(Object o) { return Json.write(o); }

    public static String bad(Resp r) { return "The studio said (" + r.status() + "): " + U.str(U.map(r.body()), Keys.ERROR); }

    public static Out run(ApChat.Ctx ctx, String name, Map<String, Object> a) {
        try {
            if (a.containsKey(AutopilotKeys._UNREADABLE)) return Out.err("Your arguments weren't readable JSON. Send them again as a JSON object.");
            if (name.equals(LOAD.name())) return loadTools(ctx, a);
            Part p = partOf(name);
            return p == null ? Out.err("No tool " + name) : p.run(ctx, name, a);
        } catch (IOException | RuntimeException e) {
            return Out.err("It failed: " + e.getMessage());
        }
    }

}
