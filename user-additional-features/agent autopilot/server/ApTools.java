package pixelstudios;

import pixelstudios.instructions.Instructions;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Auto-pilot's tools (2026-12-08): a small, fixed list, not "call any route". Each runs through the studio's own API
 * (Api.handle), so it is checked and saved exactly as the page's own request is. Tools are grouped; the owner sets each
 * group (or one tool) to allowed, ask or never on the Auto-pilot page. A tool set to never isn't offered to the model at all.
 *
 * <p>(2026-12-09, Ayan) Each group's tools live in a folder of their own, under this add-on's
 * {@code user-accessible-functionalities/} (like the open APIs' functionalities): a folder's server class is a {@link Part}.
 * A group whose folder isn't there has no tools, and the Permissions tab says to contact the app administrator.
 * What every group needs (the shared helpers below, the chat's context) stays here.
 */
final class ApTools {
    private ApTools() {}

    /** One group of tools: its own folder under user-accessible-functionalities/ (its server class implements this). */
    interface Part {
        /** Its tools (each names one of the groups below). */
        List<Tool> tools();
        /** Runs one of its tools. */
        Out run(ApChat.Ctx ctx, String name, Map<String, Object> a) throws IOException;
        /** A one-line description of a call for the chat ("Opened video r-1a2b3c"), or null for the tool's name. */
        default String summary(String name, Map<String, Object> a) { return null; }
    }

    /** Every group Auto-pilot knows, in the Permissions tab's order: id → {name, default, what it lets Auto-pilot do}.
     *  Ayan: create and edit freely, ask before building and deleting; publishing, drawing and settings never. */
    record Group(String id, String name, String mode, String what) {}
    static final List<Group> GROUPS = List.of(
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
    static final Map<String, String> GROUP_DEFAULTS = new LinkedHashMap<>();
    static { for (Group g : GROUPS) GROUP_DEFAULTS.put(g.id(), g.mode()); }

    record Tool(String name, String group, String description, Map<String, Object> schema) {}

    /**
     * (2026-12-09) A tool that is one studio route, as the page calls it: {@code path} may hold {arg} parts (filled from the
     * call, checked as ids) and end in {@code ?a,b} (query values from the call); every other argument is the body, with
     * {@code fields} (an object) as its base. {@code label} is the chat's one-line summary; {@code made} (a kind, or null)
     * records what it made or changed in "Made or changed".
     */
    record RouteTool(Tool tool, String method, String path, String label, String made) {}

    /** A group's folder whose tools are all routes: list them and the rest is done here. */
    abstract static class RoutePart implements Part, AddOns.Server {
        abstract List<RouteTool> routes();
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
            Out out = ApTools.route(r, a);
            return out.made() == null || !NEW_ITEM.contains(name) || !U.str(a, "image_id").isBlank() ? out : saveDetails(out, a);
        }
    }

    /** The tools that add a new picture to Catalog → Images. */
    static final List<String> NEW_ITEM = List.of("draw_picture", "compose_from_shapes");
    static final List<String> KINDS = List.of("character", "place", "thing");

    /**
     * (2026-12-09, Ayan: whatever Catalog items Auto-pilot makes must have proper tags, description and the other fields)
     * a new Catalog picture is refused until it has a description (what it shows, 20–2,000 characters) and tags (2–12, each
     * at most 30; character, place or thing first, then what it is, e.g. animal, jointed, 3d), plus optional aliases.
     * Null when fine (or not a new picture).
     */
    static String detailsProblem(String tool, Map<String, Object> a) {
        if ((!NEW_ITEM.contains(tool) && !tool.equals("save_3d_character") && !tool.equals("make_3d_prop")) || !U.str(a, "image_id").isBlank()) return null;
        String d = U.str(a, "description").strip();
        if (d.length() < 20 || d.length() > 2000) return "Nothing saved: give it a description (20–2,000 characters: what it shows, its look, who or what it is, how it is meant to be used) so the owner and later chats can find and judge it.";
        List<String> tags = new ArrayList<>();
        for (Object o : U.list(a.get("tags"))) tags.add(String.valueOf(o).strip().toLowerCase(java.util.Locale.ROOT));
        if (tags.size() < 2 || tags.size() > 12 || tags.stream().anyMatch(t -> t.isBlank() || t.length() > 30))
            return "Nothing saved: give 2–12 tags (each at most 30 characters): character, place or thing first, then what it is (boy, grandmother, fox, village, jointed, 3d…).";
        if (!KINDS.contains(tags.get(0))) return "Nothing saved: the first tag must be character, place or thing (what kind of picture it is); then what it is.";
        if (tags.stream().anyMatch(t -> List.of("wikimedia commons", "commons", "openverse", "ai", "ai generated", "auto-pilot", "autopilot").contains(t)))
            return "Nothing saved: where it came from is its source, not a tag; leave it out of the tags (the studio sets the source).";
        if ((tool.equals("save_3d_character") || tool.equals("make_3d_prop")) && !tags.contains("3d")) return "Nothing saved: a 3D object's tags must include 3d.";
        return null;
    }

    /** After a new picture is saved: its description, source (Auto-pilot) and aliases are set, and checked. */
    static Out saveDetails(Out out, Map<String, Object> a) throws IOException {
        String id = U.str(out.made(), "id");
        if (id.isBlank()) return out;
        Map<String, Object> body = U.obj("description", U.str(a, "description").strip(), "source", "Auto-pilot");
        if (a.get("aliases") != null) body.put("aliases", a.get("aliases"));
        Api.Resp r = api("POST", body, "images", id);
        String note = r.status() == 200 ? "" : " Its description could not be saved (" + bad(r) + "): add it with change_picture.";
        List<String> tags = new ArrayList<>();
        synchronized (Store.LOCK) { Map<String, Object> im = Store.IMAGES.get(id); if (im != null) for (Object t : U.list(im.get("tags"))) tags.add(String.valueOf(t)); }
        return new Out(out.text() + note + " Saved with description and tags [" + String.join(", ", tags) + "].", out.error(), out.made(), out.pageJob());
    }

    /** Shorthand for a route tool: name, group, label, description, method, path, then schema(…) triples. */
    static RouteTool rt(String name, String group, String label, String description, String method, String path, String made, Object... props) {
        return new RouteTool(new Tool(name, group, description, schema(props)), method, path, label, made);
    }

    /** An argument that is a JSON object (or list) the model fills in from the guide. */
    static final String OBJ = "object";

    static Out route(RouteTool r, Map<String, Object> a) throws IOException {
        if (r.method().equals("SVG")) return drawingText(U.str(a, "image_id"), U.str(a, "variant"), a);
        // (2026-12-09, found testing: a model sent compose_from_shapes' pieces as a JSON string, twice) a list or object
        // argument given as JSON text is read as that list or object
        Map<String, Object> props = U.map(r.tool().schema().get("properties"));
        for (var e : new ArrayList<>(a.entrySet())) {
            String type = U.str(U.map(props.get(e.getKey())), "type");
            if ((type.equals("array") || type.equals("object")) && e.getValue() instanceof String txt && txt.strip().matches("(?s)[\\[{].*[\\]}]"))
                try { a.put(e.getKey(), Json.parse(txt.strip())); } catch (RuntimeException bad) { /* left as it was: the studio says what's wrong */ }
        }
        String path = r.path(), q = "";
        int qi = path.indexOf('?');
        if (qi >= 0) { q = path.substring(qi + 1); path = path.substring(0, qi); }
        java.util.Set<String> used = new java.util.HashSet<>(List.of("fields", "part"));
        List<String> parts = new ArrayList<>();
        for (String seg : path.split("/")) {
            if (seg.startsWith("{") && seg.endsWith("}")) {
                String k = seg.substring(1, seg.length() - 1), v = U.str(a, k).strip();
                if (!v.matches("[A-Za-z0-9][A-Za-z0-9_.:\\-]{0,99}")) return Out.err(k + " must be an id (letters, digits, - _ . :), not “" + U.cut(v, 40) + "”.");
                parts.add(v); used.add(k);
            } else parts.add(seg);
        }
        Map<String, String> query = new LinkedHashMap<>();
        String fileOf = "";   // "@k": the Catalog picture named by argument k is sent as the uploaded file (as the page sends one)
        if (!q.isEmpty()) for (String k : q.split(",")) {
            if (k.startsWith("@")) { used.add(k.substring(1)); fileOf = U.str(a, k.substring(1)); continue; }
            used.add(k); if (a.containsKey(k) && !U.str(a, k).isBlank()) query.put(k, U.str(a, k));
        }
        Map<String, Object> body = new LinkedHashMap<>(U.map(a.get("fields")));
        for (Map.Entry<String, Object> e : a.entrySet()) if (!used.contains(e.getKey())) body.put(e.getKey(), e.getValue());
        Api.Resp res;
        if (!fileOf.isBlank()) {
            Path src;
            synchronized (Store.LOCK) {
                Map<String, Object> im = Store.IMAGES.get(fileOf);
                if (im == null) return Out.err("No Catalog picture " + U.cut(fileOf, 40) + ".");
                src = Store.ud().resolve(U.str(im, "file")).normalize();
            }
            if (!src.startsWith(Store.ud()) || !Files.isRegularFile(src)) return Out.err("That picture's file is missing.");
            Path tmp = Files.createTempFile("ap-upload-", ".part");
            try {
                Files.copy(src, tmp, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                res = Api.handle(new Api.Req(r.method(), parts, body, new byte[0], tmp, src.getFileName().toString(), query, false));
            } finally { Files.deleteIfExists(tmp); }
        } else res = api(r.method(), r.method().equals("GET") ? null : body, query, parts.toArray(String[]::new));
        if (res.status() != 200) return Out.err(bad(res));
        Map<String, Object> made = null;
        if (r.made() != null) {
            Map<String, Object> b = U.map(res.body());
            String id = U.str(b, "id");
            for (String k : List.of("image", "template", "block", "movement", "aspect", "watermark", "audio", "idea", "reel", "project", "save", "card"))
                if (id.isBlank() && b.get(k) instanceof Map<?, ?> m) id = U.str(U.map(m), "id");
            if (id.isBlank()) for (String k : List.of("image_id", "template_id", "id", "video_id", "project_id")) if (!U.str(a, k).isBlank()) { id = U.str(a, k); break; }
            String nm = U.str(b, "name").isBlank() ? (U.str(b, "title").isBlank() ? U.str(a, "name") : U.str(b, "title")) : U.str(b, "name");
            made = U.clean(U.obj("kind", r.made(), "id", id, "name", nm, "action", r.method().equals("DELETE") ? "deleted" : "changed"));
        }
        return new Out(part(json(res.body()), a) + after(r, U.map(res.body())), false, made, null);
    }

    /**
     * (2026-12-09, found testing: asked for a jointed fox chef twice, the model drew it without forearms both times and never
     * read the owner's guide that gives the joints, nesting and pivots) drawing a character or an animal needs that guide read
     * in this chat first: the owner's guides in "Characters & rigs" (a character) or "Animals & things" (an animal or bird).
     */
    static String guideFirst(ApChat.Ctx ctx, RouteTool r, Map<String, Object> a) {
        if (!List.of("draw_picture", "compose_from_shapes").contains(r.tool().name())) return null;
        // (2026-12-09, found testing: "Raju 2" was saved as a new picture four times while being fixed) one name, one picture
        String want = U.str(a, "image_id").isBlank() ? U.str(a, "name").strip() : "";   // redoing a picture keeps its name
        synchronized (Store.LOCK) {
            for (Map<String, Object> x : Store.IMAGES.values()) if (!want.isEmpty() && U.str(x, "name").equalsIgnoreCase(want))
                return "Nothing saved: a picture called “" + U.str(x, "name") + "” is already in the Catalog (" + U.str(x, "id") + "). To fix or redo it, use change_drawing (or compose_from_shapes with image_id) on " + U.str(x, "id") + "; for a different picture, give it a name of its own.";
        }
        if (ctx == null || !r.tool().name().equals("draw_picture")) return null;
        List<String> tags = new ArrayList<>();
        for (Object o : U.list(a.get("tags"))) tags.add(String.valueOf(o).toLowerCase(java.util.Locale.ROOT));
        String group = tags.contains("animal") || tags.contains("bird") ? "Animals & things" : tags.contains("character") ? "Characters & rigs" : null;
        if (group == null) return null;
        List<String> ids = new ArrayList<>(), lines = new ArrayList<>();
        try {
            for (Map<String, Object> g : U.maps(U.map(api("GET", null, "guides").body()).get("guides")))
                if (U.str(g, "group").equals(group) && U.str(g, "when").toLowerCase(java.util.Locale.ROOT).contains("draw")) { ids.add(U.str(g, "id")); lines.add(U.str(g, "id") + " “" + U.str(g, "title") + "”"); }
        } catch (IOException e) { return null; }
        if (ids.isEmpty()) return null;
        for (Map<String, Object> m : U.maps(ctx.c.get("messages")))
            for (Map<String, Object> k : U.maps(m.get("calls"))) if (U.str(k, "name").equals("read_guide") && ids.contains(U.str(U.map(k.get("args")), "name").isBlank() ? U.str(U.map(k.get("args")), "id") : U.str(U.map(k.get("args")), "name"))) return null;
        return "Nothing saved yet. Before drawing " + (group.startsWith("Animals") ? "an animal" : "a character") + ", read the owner's guide for it with read_guide: " + String.join(", ", lines)
                + ". It gives the joints, how the parts nest and where each pivot goes; then draw it that way. Or, often better looking: put it together from the drawing desk's ready-made pieces (drawing_shapes, then compose_from_shapes), already on the rig.";
    }

    /** (2026-12-09, found testing: new characters were drawn from nothing and looked like mannequins) a drawing's SVG text, to start from. */
    static Out drawingText(String id, String variant, Map<String, Object> a) throws IOException {
        if (!id.matches("[A-Za-z0-9][A-Za-z0-9_.:\\-]{0,99}")) return Out.err("image_id must be an id.");
        String file, name;
        synchronized (Store.LOCK) {
            Map<String, Object> im = Store.IMAGES.get(id);
            if (im == null) return Out.err("No picture " + id + ". search_catalog finds them.");
            file = U.str(im, "file"); name = U.str(im, "name");
            if (!variant.isBlank()) {
                Map<String, Object> v = null;
                for (Map<String, Object> x : U.maps(im.get("variants"))) if (U.str(x, "id").equals(variant) || U.str(x, "name").equalsIgnoreCase(variant)) v = x;
                if (v == null) return Out.err("“" + name + "” has no variant " + variant + ".");
                file = U.str(v, "file");
            }
        }
        if (!file.toLowerCase(java.util.Locale.ROOT).endsWith(".svg")) return Out.err("“" + name + "” isn't an SVG drawing.");
        Path f = Store.ud().resolve(file).normalize();
        if (!f.startsWith(Store.ud()) || !Files.isRegularFile(f)) return Out.err("Its file is missing.");
        return Out.ok(part(Files.readString(f), a));
    }

    /** (2026-12-09, found testing: drawings were never checked, and parts were missing) what to do next, after a drawing. */
    static String after(RouteTool r, Map<String, Object> b) {
        String n = r.tool().name();
        if (!List.of("draw_picture", "change_drawing", "add_variant", "change_variant", "compose_from_shapes").contains(n)) return "";
        List<Object> rig = U.list(b.get("rig"));
        StringBuilder t = new StringBuilder("\n\n");
        if (!rig.isEmpty()) {
            List<String> missing = new ArrayList<>();
            boolean animal = U.list(b.get("tags")).stream().anyMatch(x -> List.of("animal", "bird").contains(String.valueOf(x)));
            for (String want : List.of("head", "arm-l", "arm-r", "forearm-l", "forearm-r", "leg-l", "leg-r", "shin-l", "shin-r"))
                if (!rig.contains(want) && !animal) missing.add(want);
            // (found testing) the desk names them eyes / eye-l + eye-r, and mouth-closed + mouth-open (talking needs the open one)
            if (!animal && !rig.contains("eyes") && !(rig.contains("eye-l") && rig.contains("eye-r"))) missing.add("eyes (blinking)");
            if (!animal && !rig.contains("mouth-open") && !rig.contains("mouth")) missing.add("mouth-open (talking)");
            t.append("Movable parts found: ").append(rig).append(". ");
            if (!missing.isEmpty() && rig.contains("head")) t.append("A jointed character usually also has: ").append(missing).append(" (see the guide on jointed characters). ");
            if (rig.contains("arm-l") && rig.contains("leg-l") && !animal)
                t.append("Joints to check against (the house rig, viewBox 0 0 200 400): neck 100 146, shoulders 54.5 / 145.5 162, elbows y 210, hips 89 / 111 252, knees y 316, soles y 380; the head, ears, hair and each limb's top must overlap the body, never float apart. ");
        } else if (n.equals("draw_picture") || n.equals("compose_from_shapes") && U.list(b.get("tags")).contains("character")) t.append("It has no movable parts (no ps-… groups): fine for a place or a still thing, not for a character that moves. ");
        t.append("Now look at it with look_at_picture").append(n.contains("variant") ? " (with its variant)" : "")
         .append(": ask how it looks against the brief (face, hair, clothes and colours, proportions, the prop, anything floating or missing), not about ids, which a picture doesn't show. Fix what it finds with ")
         .append(n.contains("variant") ? "change_variant" : "change_drawing").append(", changing only the pieces that are wrong (don't redraw it all), and look again until it matches.");
        return t.toString();
    }

    static Map<String, Object> schema(Object... props) {   // name, type, description, required(bool) …
        Map<String, Object> p = new LinkedHashMap<>();
        List<Object> req = new ArrayList<>();
        for (int i = 0; i + 3 < props.length + 1; i += 4) {
            String type = (String) props[i + 1];
            Map<String, Object> d = U.obj("type", type, "description", props[i + 2]);
            // (2026-12-09) a list described as "[{…}]" holds objects (compose_from_shapes' pieces), else strings
            if (type.equals("array")) d.put("items", U.obj("type", String.valueOf(props[i + 2]).startsWith("[{") ? "object" : "string"));
            p.put((String) props[i], d);
            if (Boolean.TRUE.equals(props[i + 3])) req.add(props[i]);
        }
        return U.obj("type", "object", "properties", p, "required", req);
    }

    /** The groups' folders that are installed (an add-on with a problem, e.g. not built, doesn't count). */
    static List<Part> parts() {
        List<Part> out = new ArrayList<>();
        for (AddOns.AddOn a : AddOns.ON.values()) if (a.problem() == null && a.server() instanceof Part p) out.add(p);
        return out;
    }
    static List<Tool> tools() {
        List<Tool> out = new ArrayList<>();
        for (Part p : parts()) out.addAll(p.tools());
        if (!out.isEmpty()) out.add(LOAD);
        return out;
    }
    /** Groups that have at least one tool installed. */
    static Set<String> installed() {
        Set<String> out = new LinkedHashSet<>();
        for (Tool t : tools()) if (t != LOAD) out.add(t.group());
        return out;
    }

    /**
     * (2026-12-09, found testing on FreeLLMAPI: one question cost 467,000 tokens with 116 tools sent on every call) A chat
     * starts with the everyday groups; the rest are loaded when the task needs them (load_tools), and stay for that chat.
     */
    static final Set<String> CORE = Set.of("reading", "guides", "pictures", "drafting", "creating");
    static final Tool LOAD = new Tool("load_tools", "tools", "Load more groups of tools for this chat when the task needs them (they stay loaded). The groups are listed in your instructions under “More tools”.",
            schema("groups", "array", "Group ids, e.g. [\"drawing\", \"templates\"]", true));

    /** The groups a chat can load: installed, not core, not set to never. */
    static List<Group> loadable(Map<String, Object> settings) {
        Set<String> have = installed();
        List<Group> out = new ArrayList<>();
        for (Group g : GROUPS) if (!CORE.contains(g.id()) && have.contains(g.id()) && !U.str(U.map(settings.get("permissions")), g.id()).equals("never")
                && !(U.str(U.map(settings.get("permissions")), g.id()).isEmpty() && g.mode().equals("never"))) out.add(g);
        return out;
    }

    /** The "More tools" lines for the chat model's instructions. */
    static String moreTools(Map<String, Object> settings, List<Object> loaded) {
        StringBuilder b = new StringBuilder();
        for (Group g : loadable(settings)) b.append("- ").append(g.id()).append(loaded.contains(g.id()) ? " (loaded)" : "").append(": ").append(g.name()).append(". ").append(g.what()).append("\n");
        return b.toString();
    }

    static Out loadTools(ApChat.Ctx ctx, Map<String, Object> a) {
        Map<String, Object> s = ApData.settings();
        List<String> ok = new ArrayList<>(), bad = new ArrayList<>();
        Set<String> can = new LinkedHashSet<>();
        for (Group g : loadable(s)) can.add(g.id());
        List<Object> loaded = U.list(ctx.c.get("tool_groups"));
        for (Object o : U.list(a.get("groups"))) { String g = String.valueOf(o).strip(); if (can.contains(g)) { if (!loaded.contains(g)) loaded.add(g); ok.add(g); } else bad.add(g); }
        ctx.c.put("tool_groups", new ArrayList<>(loaded));
        List<String> names = new ArrayList<>();
        for (Tool t : tools()) if (ok.contains(t.group())) names.add(t.name());
        // (2026-12-09) say plainly why a group can't be loaded: its folder isn't installed, the owner switched it off, or no such group
        Set<String> have = installed();
        List<String> why = new ArrayList<>();
        for (String g : bad) {
            Group known = null;
            for (Group x : GROUPS) if (x.id().equals(g)) known = x;
            why.add(known == null ? g + ": no such group"
                    : CORE.contains(g) && have.contains(g) ? g + ": already yours"
                    : !have.contains(g) ? g + " (" + known.name() + "): not installed in this studio, so its tools aren't available; tell the owner it would need adding"
                    : g + " (" + known.name() + "): switched off by the owner");
        }
        String whyText = String.join("; ", why);
        return ok.isEmpty() ? Out.err("Can't load " + whyText + ". You can load: " + can + ".")
                : Out.ok("Loaded " + ok + (bad.isEmpty() ? "" : " (not " + whyText + ")") + ". Their tools are yours from your next step: " + String.join(", ", names) + ".");
    }
    private static Part partOf(String tool) {
        for (Part p : parts()) for (Tool t : p.tools()) if (t.name().equals(tool)) return p;
        return null;
    }

    static Tool tool(String name) { for (Tool t : tools()) if (t.name().equals(name)) return t; return null; }

    /** allowed | ask | never for a tool: its own setting, else its group's. The pause switch makes every tool wait. */
    static String mode(Map<String, Object> settings, Tool t) {
        if (t == LOAD) return "allowed";
        Map<String, Object> perm = U.map(settings.get("permissions"));
        String own = U.str(perm, "tool:" + t.name());
        String m = List.of("allowed", "ask", "never").contains(own) ? own : U.str(perm, t.group());
        return List.of("allowed", "ask", "never").contains(m) ? m : GROUP_DEFAULTS.getOrDefault(t.group(), "ask");
    }

    /** The tools offered to the model: every installed one not set to never. */
    static List<Map<String, Object>> offered(Map<String, Object> settings) { return offered(settings, null); }

    /** loaded: the groups this chat loaded (null = every group, as before). */
    static List<Map<String, Object>> offered(Map<String, Object> settings, List<Object> loaded) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Tool t : tools()) {
            if (mode(settings, t).equals("never")) continue;
            if (loaded != null && t != LOAD && !CORE.contains(t.group()) && !loaded.contains(t.group())) continue;
            if (loaded == null && t == LOAD) continue;
            out.add(U.obj("name", t.name(), "description", t.description(), "schema", t.schema()));
        }
        return out;
    }

    /** A one-line description of a call for the chat ("Imported a draft into video r-1a2b3c"). */
    static String summary(String name, Map<String, Object> a) {
        Part p = partOf(name);
        String s = p == null ? null : p.summary(name, a);
        return s == null ? name : s;
    }

    // ------------------------------------------------------------ running
    /** What a tool gives back: text for the model, and what the chat records (made: something created/changed, page_job: work for an open page). */
    record Out(String text, boolean error, Map<String, Object> made, Map<String, Object> pageJob) {
        static Out ok(String t) { return new Out(t, false, null, null); }
        static Out err(String t) { return new Out(t, true, null, null); }
    }

    /** The studio's own route, as the page calls it. */
    static Api.Resp api(String method, Map<String, Object> body, String... parts) throws IOException {
        return api(method, body, Map.of(), parts);
    }
    /** With a query (?wait=1, ?q=…), as the page sends it (2026-12-09). */
    static Api.Resp api(String method, Map<String, Object> body, Map<String, String> query, String... parts) throws IOException {
        return Api.handle(new Api.Req(method, List.of(parts), body == null ? new LinkedHashMap<>() : body, new byte[0], null, "", query, false));
    }

    static final int PART = 12_000;   // a tool's answer is cut into parts of this many characters

    static String part(String text, Map<String, Object> a) {
        int n = Math.max(1, (int) U.num(a, "part")), parts = Math.max(1, (text.length() + PART - 1) / PART);
        if (n > parts) return "There are only " + parts + " part(s).";
        String s = text.substring((n - 1) * PART, Math.min(text.length(), n * PART));
        return parts == 1 ? s : s + "\n\n[part " + n + " of " + parts + (n < parts ? ": ask for part " + (n + 1) + " for more" : "") + "]";
    }

    static String json(Object o) { return Json.write(o); }

    static String bad(Api.Resp r) { return "The studio said (" + r.status() + "): " + U.str(U.map(r.body()), "error"); }

    static Out run(ApChat.Ctx ctx, String name, Map<String, Object> a) {
        try {
            if (a.containsKey("_unreadable")) return Out.err("Your arguments weren't readable JSON. Send them again as a JSON object.");
            if (name.equals(LOAD.name())) return loadTools(ctx, a);
            Part p = partOf(name);
            return p == null ? Out.err("No tool " + name) : p.run(ctx, name, a);
        } catch (IOException | RuntimeException e) {
            return Out.err("It failed: " + e.getMessage());
        }
    }

    /** A guide file for agents (main.md…) or one of the owner's guides (gd-…): used by the guides' tools and by the writing model. */
    static String guideText(String name) throws IOException {
        if (name.matches("gd-[a-z0-9]{4,12}")) {
            Map<String, Object> g = U.map(api("GET", null, "guides").body());
            for (Map<String, Object> x : U.maps(g.get("guides"))) if (U.str(x, "id").equals(name)) return "# " + U.str(x, "title") + "\n\n" + U.str(x, "text");
            return null;
        }
        Path dir = AddOns.agentDocs();
        if (dir == null || !name.matches("[a-z0-9-]{1,60}\\.md")) return null;
        Path f = dir.resolve(name);
        return Files.isRegularFile(f) ? Files.readString(f) : null;
    }

    /** The studio's format guides the writing model may ask for by name, besides video-json.md and rules.md it always gets. */
    static final List<String> FORMAT_GUIDES = List.of("templates.md", "media.md", "local-models.md", "scripts.md", "lessons.md", "main.md");

    /**
     * (2026-12-09, Ayan: "make sure the agent has all the resources and proper instructions to write a complete script
     * utilizing all of the resources") Everything a video document can name, in short lines: templates and blocks, the
     * project's voice cards and the voice emotions, movements and movable aspects, the Catalog's pictures (3D, rigged,
     * variants), sounds and music, background videos, watermarks, generators and the models on this Mac.
     */
    /** A Catalog picture that looks like an emoji: the "(bold)" glow props (tag bold). The owner dislikes them in videos (2026-12-09). */
    static boolean icon(Map<String, Object> x) {
        return U.list(x.get("tags")).contains("bold") || U.str(x, "name").matches("(?s).*\\((moving, )?bold\\)\\s*");
    }

    /**
     * (2026-12-09, found testing: the writing model gave a voice the model "lm-goonj", not the goonj model's id) A voices
     * entry whose model isn't a voice model's id gets the voice model its words name (goonj, kokoro…), else the first one.
     * Returns a note for the draft's line ("" when nothing changed).
     */
    static String fixVoiceModels(Map<String, Object> doc) {
        List<Map<String, Object>> voices = U.maps(doc.get("voices"));
        if (voices.isEmpty()) return "";
        List<Map<String, Object>> vm = new ArrayList<>();
        try {
            for (Map<String, Object> m : U.maps(U.map(api("GET", null, "state").body()).get("local_models"))) if (U.str(m, "role").equals("voice")) vm.add(m);
        } catch (IOException e) { return ""; }
        if (vm.isEmpty()) return "";
        List<String> fixed = new ArrayList<>();
        for (Map<String, Object> v : voices) {
            String given = U.str(v, "model");
            if (vm.stream().anyMatch(m -> U.str(m, "id").equals(given))) continue;
            Map<String, Object> pick = vm.get(0);
            for (String w : given.toLowerCase(java.util.Locale.ROOT).split("[^a-z0-9]+"))
                if (w.length() > 2 && !w.equals("lm")) for (Map<String, Object> m : vm) if (U.str(m, "name").toLowerCase(java.util.Locale.ROOT).contains(w)) { pick = m; break; }
            v.put("model", U.str(pick, "id"));
            fixed.add("“" + U.str(v, "name") + "” " + (given.isBlank() ? "(none)" : given) + " → " + U.str(pick, "id"));
        }
        return fixed.isEmpty() ? "" : " Voice models corrected to real ones: " + String.join(", ", fixed) + ".";
    }

    static final List<String> CAST_KEYS = List.of("x", "lift", "size", "faces", "talks", "delay", "block", "settings", "moves", "enter", "exit", "path", "rotate", "opacity", "z", "actions", "overlap_ok", "hide", "pose");

    /**
     * (2026-12-09, found testing: one wrong field — "name", an action like "talk" in moves, a "hide" that wasn't a list —
     * made the studio leave a scene's whole cast out, so nobody moved) keeps each cast character's good parts: drops keys
     * the studio doesn't know, moves that aren't movements made of steps, and a hide that isn't a short list of names.
     * Returns a note ("" when nothing changed).
     */
    static String cleanCasts(Map<String, Object> doc) {
        List<String> dropped = new ArrayList<>();
        int i = 0;
        for (Map<String, Object> sc : U.maps(doc.get("scenes"))) {
            i++;
            for (Map<String, Object> m : U.maps(U.map(sc.get("cast")).get("characters"))) {
                for (String k : new ArrayList<>(m.keySet())) if (!CAST_KEYS.contains(k)) { m.remove(k); dropped.add(i + ":" + k); }
                if (m.containsKey("moves")) {
                    List<Object> keep = new ArrayList<>();
                    for (Object mv : U.list(m.get("moves"))) {
                        Map<String, Object> found = Movements.get(String.valueOf(mv));
                        if (found != null && !U.truthy(found, "action")) keep.add(mv);
                        else { dropped.add(i + ":move " + mv); if (found != null && U.str(found, "id").equals("talk")) m.put("talks", true); }
                    }
                    if (keep.isEmpty()) m.remove("moves"); else m.put("moves", keep);
                }
                if (m.containsKey("hide") && !(m.get("hide") instanceof List<?> h && h.size() <= 40 && h.stream().allMatch(o -> o instanceof String))) { m.remove("hide"); dropped.add(i + ":hide"); }
            }
        }
        return dropped.isEmpty() ? "" : " Cast fields the studio doesn't take were dropped so the casts stay (scene:field): " + String.join(", ", dropped.subList(0, Math.min(20, dropped.size()))) + ".";
    }

    /** The issues whose fix loses something (no choices, "left out"), as "where: problem" lines, at most 15. */
    static List<String> lossy(Map<String, Object> body) {
        List<String> out = new ArrayList<>();
        for (Map<String, Object> i : U.maps(body.get("issues")))
            if (U.list(i.get("choices")).isEmpty() && U.str(i, "problem").contains("left out") && out.size() < 15) out.add(U.str(i, "where") + ": " + U.cut(U.str(i, "problem"), 300));
        return out;
    }

    /** (2026-12-09, found testing) scenes that show characters but give none of them a movement or pose: a note for the draft's line. */
    /** (2026-12-09, Ayan: write covers too) a note when the cover maker is installed and the document has no cover or covers. */
    static String coverNote(Map<String, Object> doc) {
        if (!AddOns.has("cover-maker")) return "";
        boolean cover = doc.get("cover") instanceof Map<?, ?> m && !m.isEmpty(), more = !U.list(doc.get("covers")).isEmpty();
        return cover && more ? "" : " It has no " + (!cover ? "cover" : "covers (one or two more)") + ": add " + (!cover ? "cover" : "covers") + " (the cover design, see the owner's format) so every video has its thumbnails.";
    }

    static String stillCharacters(Map<String, Object> doc) {
        List<String> still = new ArrayList<>();
        int i = 0;
        for (Map<String, Object> sc : U.maps(doc.get("scenes"))) {
            i++;
            if (U.list(U.map(sc.get("images")).get("characters")).isEmpty()) continue;
            boolean acts = false;
            for (Map<String, Object> m : U.maps(U.map(sc.get("cast")).get("characters")))
                if (U.truthy(m, "talks") || !U.list(m.get("moves")).isEmpty() || !U.str(m, "pose").isBlank() || !U.str(m, "block").isBlank() || !U.map(m.get("path")).isEmpty() || !U.list(m.get("actions")).isEmpty()) acts = true;
            if (!acts) still.add(String.valueOf(i));
        }
        return still.isEmpty() ? "" : " Scene(s) " + String.join(", ", still) + " show characters that don't move or act (none talks or has moves or a pose): give a fix so each acts (the speaker talking, the others reacting).";
    }

    /** The emoji-like icon pictures a video document uses (by Catalog id or name), at most 12. */
    static List<String> iconsIn(Map<String, Object> doc) {
        String text = Json.write(doc);
        List<String> out = new ArrayList<>();
        try {
            for (Map<String, Object> x : U.maps(U.map(api("GET", null, "state").body()).get("images")))
                if (icon(x) && out.size() < 12 && (text.contains("\"" + U.str(x, "id") + "\"") || text.contains("\"" + U.str(x, "name").replace("\"", "\\\"") + "\""))) out.add(U.str(x, "name"));
        } catch (IOException e) { return out; }
        for (Map<String, Object> i : U.maps(doc.get("images")))   // ones the document brings itself, named like the icon set
            if (icon(i) && !out.contains(U.str(i, "name")) && out.size() < 12) out.add(U.str(i, "name"));
        return out;
    }

    static String studioResources(String pid) throws IOException {
        Map<String, Object> st = U.map(api("GET", null, "state").body());
        StringBuilder b = new StringBuilder();
        Map<String, Object> t = U.map(st.get("templates"));
        b.append("## Templates (scene → template)\n");
        for (Map<String, Object> x : U.maps(t.get("templates")))
            b.append("- ").append(U.str(x, "id")).append(": ").append(U.str(x, "name")).append(U.truthy(x, "builtin") ? "" : " (the owner's)").append(" — ").append(U.cut(U.str(x, "note"), 160))
             .append(" needs ").append(Json.write(x.get("needs"))).append("\n");
        b.append("\n## Blocks by slot (a template's parts; a scene can change its template's settings)\n");
        Map<String, List<String>> bySlot = new LinkedHashMap<>();
        for (Map<String, Object> x : U.maps(t.get("blocks"))) bySlot.computeIfAbsent(U.str(x, "kind"), k -> new ArrayList<>()).add(U.str(x, "id") + " (" + U.cut(U.str(x, "name"), 40) + ")");
        for (Map.Entry<String, List<String>> e : bySlot.entrySet()) b.append("- ").append(e.getKey()).append(": ").append(String.join(", ", e.getValue())).append("\n");
        for (Map<String, Object> p : U.maps(st.get("projects"))) if (U.str(p, "id").equals(pid)) {
            b.append("\n## This project's voice cards (voice_pick)\n");
            for (Map<String, Object> v : U.maps(p.get("voices"))) b.append("- ").append(U.str(v, "id")).append(": ").append(U.str(v, "name")).append(" ").append(U.cut(Json.write(U.clean(new LinkedHashMap<>(v))), 200)).append("\n");
            if (U.maps(p.get("voices")).isEmpty()) b.append("(none: scenes use the project's default voice; leave voice_pick out)\n");
            b.append("This project's cards (characters, places, things): ");
            List<String> cards = new ArrayList<>();
            for (Map<String, Object> i : U.maps(p.get("images"))) cards.add(U.str(i, "id") + " " + U.str(i, "name") + " (" + U.str(i, "kind") + ")");
            b.append(cards.isEmpty() ? "none" : String.join("; ", cards)).append("\n");
        }
        b.append("\n## Voice emotions (a scene's emotion)\n").append(String.join(", ", U.map(st.get("voice_emotions")).keySet())).append("\n");
        // (2026-12-09, found testing: a writer put "talk", "nod" and "idle" in a cast's moves; those are actions, not movements
        // made of steps, so every scene's cast was left out) only movements made of steps go in moves, by type
        Map<String, List<String>> byType = new LinkedHashMap<>();
        List<String> actions = new ArrayList<>();
        for (Map<String, Object> x : U.maps(st.get("movements"))) {
            String line = U.str(x, "id") + " (" + U.cut(U.str(x, "name"), 30) + ")";
            if (U.truthy(x, "action")) actions.add(line);
            else byType.computeIfAbsent(U.str(x, "type").isBlank() ? "rigged-2d" : U.str(x, "type"), k -> new ArrayList<>()).add(line);
        }
        b.append("\n## Movements for a cast member's moves (made of steps; only these ids go in moves, of the picture's type)\n");
        for (Map.Entry<String, List<String>> e : byType.entrySet()) b.append("- ").append(e.getKey()).append(": ").append(String.join(", ", e.getValue())).append("\n");
        b.append("\n## Actions (never in moves: talks: true makes the speaker talk and blink; a cast block such as talking, wave-hello or walk-in does the others)\n")
         .append(String.join(", ", actions)).append("\n");
        List<String> asp = new ArrayList<>();
        for (Map<String, Object> x : U.maps(st.get("aspects"))) asp.add(U.str(x, "id"));
        b.append("\n## Movable aspects (named parts a drawing may have)\n").append(String.join(", ", asp)).append("\n");
        b.append("\n## Catalog → Images (Catalog image ids; 3D = a .glb model, rigged = has movable parts, icon = emoji-like, don't use)\n");
        int n = 0;
        for (Map<String, Object> x : U.maps(st.get("images"))) {
            if (n++ >= 300) { b.append("… and more: search_catalog finds them\n"); break; }
            List<String> flags = new ArrayList<>();
            if (U.truthy(x, "model")) flags.add("3D");
            if (!U.list(x.get("rig")).isEmpty()) flags.add("rigged");
            if (U.truthy(x, "lottie")) flags.add("lottie");
            if (icon(x)) flags.add("icon");
            List<String> vs = new ArrayList<>();
            for (Map<String, Object> v : U.maps(x.get("variants"))) vs.add(U.str(v, "name"));
            b.append("- ").append(U.str(x, "id")).append(": ").append(U.cut(U.str(x, "name"), 60)).append(flags.isEmpty() ? "" : " [" + String.join(", ", flags) + "]")
             .append(U.list(x.get("tags")).isEmpty() ? "" : " tags " + U.list(x.get("tags"))).append(vs.isEmpty() ? "" : " variants " + vs).append("\n");
        }
        b.append("\n## Catalog → Audios (sfx and music by id)\n");
        n = 0;
        for (Map<String, Object> x : U.maps(st.get("audio"))) {
            if (U.list(x.get("tags")).contains("scene voice")) continue;
            if (n++ >= 300) { b.append("… and more: search_catalog finds them\n"); break; }
            b.append("- ").append(U.str(x, "id")).append(": ").append(U.cut(U.str(x, "name"), 60)).append(" (").append(U.str(x, "kind")).append(U.num(x, "duration") > 0 ? String.format(java.util.Locale.ROOT, ", %.1f s", U.num(x, "duration")) : "").append(")\n");
        }
        List<String> vids = new ArrayList<>();
        for (Map<String, Object> x : U.maps(st.get("videos"))) if (vids.size() < 80) vids.add(U.str(x, "id") + " " + U.cut(U.str(x, "name"), 40));
        b.append("\n## Catalog → Videos (scene backgrounds)\n").append(vids.isEmpty() ? "none" : String.join("; ", vids)).append("\n");
        List<String> wm = new ArrayList<>();
        for (Map<String, Object> x : U.maps(st.get("watermarks"))) wm.add(U.str(x, "id") + " " + U.cut(U.str(x, "name"), 40) + " (" + U.str(x, "kind") + ")");
        b.append("\n## Watermarks (brand)\n").append(wm.isEmpty() ? "none" : String.join("; ", wm)).append("\n");
        List<String> gens = new ArrayList<>();
        for (Map<String, Object> x : U.maps(st.get("generators"))) gens.add(U.str(x, "id") + " (" + U.str(x, "medium") + ", " + U.str(x, "kind") + ")");
        b.append("\n## Generators (a card's gen.via)\n").append(String.join(", ", gens)).append("\n");
        List<String> lm = new ArrayList<>();
        for (Map<String, Object> x : U.maps(st.get("local_models"))) lm.add(U.str(x, "id") + " " + U.str(x, "name") + " (" + U.str(x, "role") + ", " + U.str(x, "status") + ")");
        b.append("\n## Models on this Mac\n").append(lm.isEmpty() ? "none" : String.join("; ", lm)).append("\n");
        return b.toString();
    }

    /** (2026-12-09, Ayan) The owner's own guides as an index only (id, group, title, when to use it): the models get this
     *  and ask for a guide when they need it (read_guide, or the writing model's need_guides), instead of every guide's text. */
    static String guideIndex() {
        try {
            StringBuilder sb = new StringBuilder();
            for (Map<String, Object> x : U.maps(U.map(api("GET", null, "guides").body()).get("guides"))) {
                sb.append("- ").append(U.str(x, "id")).append(": ");
                if (!U.str(x, "group").isBlank()) sb.append("[").append(U.str(x, "group")).append("] ");
                sb.append(U.str(x, "title"));
                if (!U.str(x, "when").isBlank()) sb.append(" (when: ").append(U.cut(U.str(x, "when"), 200)).append(")");
                sb.append("\n");
            }
            return sb.toString();
        } catch (IOException | RuntimeException e) { return ""; }
    }

    /** (2026-12-09, Ayan) A project's own instructions and its Creation style picks (its page → User instructions), as the
     *  agents' project-instructions/<id>.md has them; "" for no such project. */
    static String projectInstructions(String pid) {
        if (pid == null || pid.isBlank()) return "";
        synchronized (Store.LOCK) { return Store.PROJECTS.containsKey(pid) ? Instructions.projectText(pid) : ""; }
    }

    /** A check's summary and issues, as a tool's answer. */
    static String issues(Map<String, Object> body) {
        Map<String, Object> o = U.obj("summary", body.get("summary"), "issues", body.get("issues"));
        if (body.containsKey("blocked")) o.put("blocked", body.get("blocked"));
        // (2026-12-09, found testing: a model rewrote a draft four times for issues that had default fixes, then never created it)
        int lost = lossy(body).size(), all = U.maps(body.get("issues")).size();
        Object blk = body.get("blocked");
        String note = !(blk == null || blk.equals(Boolean.FALSE) || String.valueOf(blk).isBlank()) ? "\nSomething blocks creating it (blocked): fix that first."
                : all == 0 ? "\nNo issues: it can be created."
                : (lost > 0 ? "\n" + lost + " issue(s) would leave something out (their problem ends “left out”): fix those with write_video_document (draft_id + fix) unless losing it is fine. " : "\n")
                  + (all - lost > 0 ? (all - lost) + " issue(s) have a default fix that create_video applies; they don't block creating." : "");
        return part(json(o), Map.of()) + note;
    }

    /** issue id → choice, from a tool's choices_json (empty when missing or unreadable). */
    static Map<String, Object> choices(Map<String, Object> a) {
        String c = U.str(a, "choices_json");
        if (c.isBlank()) return new LinkedHashMap<>();
        try { return U.map(Json.parse(c)); } catch (RuntimeException e) { return new LinkedHashMap<>(); }
    }
}
