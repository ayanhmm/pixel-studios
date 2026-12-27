package pixelstudios.addons.autopilot.api;

import pixelstudios.util.Computer;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One permission group of Auto-pilot's tools. Every group Auto-pilot knows is in {@link #ALL}, in the Permissions tab's
 * order: id → {name, default, what it lets Auto-pilot do}.
 * The owner: create and edit freely, ask before building and deleting; publishing, drawing and settings never.
 */
public record ToolGroup(String id, String name, String mode, String what) {
    public ToolGroup {   // "on this Mac" is "on this PC" on Windows
        name = Computer.words(name);
        what = Computer.words(what);
    }

    public static final List<ToolGroup> ALL = List.of(
        new ToolGroup("reading", "Reading the studio", "allowed", "Look at your projects, videos and the Catalog, and how a build is going. Changes nothing."),
        new ToolGroup("guides", "Reading the guides", "allowed", "Read the guides for AI agents and your own how-to guides, or ask a reading model a question about them. Changes nothing."),
        new ToolGroup("pictures", "Looking at pictures and videos", "allowed", "Show a Catalog picture, or a moment of a built video, to a model that can see, to check what's in it. Changes nothing; uses a model that sees."),
        new ToolGroup("drafting", "Writing and checking video documents", "allowed", "Have the writing model write a video document (a draft, kept in the chat), and check it against a project or video. Nothing is made yet."),
        new ToolGroup("creating", "Creating and changing videos and projects", "allowed", "Make new videos and projects from drafts, and import a draft into an existing video. This chat's Revert puts them back."),
        new ToolGroup("scenes", "Scenes and video settings", "allowed", "Change a video's settings and its scenes (words, length, order, copies, lip sync and who talks), read a video's warnings, captions, thumbnails, and a project's settings."),
        new ToolGroup("images", "Pictures and cards", "allowed", "Rename, tag and tidy Catalog pictures, take a background off, find open-licence pictures and save them, and set the characters, places, things and video (moving background) cards of videos and projects, also from a Catalog picture or video, with Generate prompts. Make covers from the cover templates."),
        new ToolGroup("drawing", "Drawing pictures", "allowed", "Draw pictures as SVG (characters with movable parts, places, things), change or crop a drawing, and add variants, with the drawing desk's ready-made shapes."),
        new ToolGroup("templates", "Templates and blocks", "allowed", "Make and change your own templates and blocks: their parts, cast, what they need, notes, sound effects, elements and tags."),
        new ToolGroup("movements", "Movements and movable parts", "allowed", "Make and change movements and movable aspects, and set how a rigged picture moves."),
        new ToolGroup("voices", "Voices and the voice studio", "allowed", "Make scene voices on your voice model on this Mac, extra voice pieces, voice effects and voices saved to the Catalog, and voice cards. Uses your Mac's time."),
        new ToolGroup("sounds", "Sounds and music", "allowed", "Find open-licence sounds and music and save them, set a video's music and a project's sounds, a sound's details and trigger words, the effects a scene's words suggest, and sound effects on scenes and templates."),
        new ToolGroup("film", "Film editor", "allowed", "Read and change a video's edit (tracks, cuts, overlays), render it, save versions, and the film editor's own projects. Uses your Mac's time."),
        new ToolGroup("watermarks", "Watermarks", "allowed", "Make text watermarks and folders, and place watermarks on projects, videos and scenes."),
        new ToolGroup("characters3d", "3D characters", "allowed", "Build 3D characters from the builder's parts and save them with props worn as ornaments (an Auto-pilot page saves the model; the studio opens one itself if none is open)."),
        new ToolGroup("blocky", "Blocky 3D art", "allowed", "List what the Blocky prop maker and world maker can make, then make blocky props (more than 60 recipes with sliders) and blocky worlds (lands, buildings, weather, cameras) and save them to Catalog → Images (an Auto-pilot page draws them)."),
        new ToolGroup("props3d", "3D props, worlds and movements", "allowed", "Make 3D props from recipes or shapes, keep prop recipes, make smooth 3D worlds (with a camera flight if asked) and 3D scenes (characters acting in a town), and make or import 3D movements (an Auto-pilot page builds them)."),
        new ToolGroup("look3d", "Looking at 3D objects", "allowed", "Look at a 3D prop or character from several sides; the picture shows in the chat. It only reads."),
        new ToolGroup("reviews", "Reviews", "allowed", "Read the owner's review comments on a video (pinned to a time on it or on a scene) and mark the ones it fixed as picked by the agent, with a note. Only the owner resolves them."),
        new ToolGroup("ideas", "Ideas", "allowed", "Add and change ideas on the Idea Board, and make a script-only video from one."),
        new ToolGroup("workflows", "Workflows", "allowed", "Read, make and change your workflows (chains of Auto-pilot steps), see what each one's alerts say, and start a run. Starting a run asks you first; a run's steps only use their own tools."),
        new ToolGroup("debugging", "Debugging chats and workflow runs", "allowed", "Look into one of Auto-pilot's chats or workflow runs: what failed, what kept failing, where it waited or lagged, and where it got stuck. Changes nothing."),
        new ToolGroup("issues", "Raising issues", "allowed", "Raise an issue about something that went wrong: it is kept in the studio, and sent to the issue form once one is set up. Raising one asks you first."),
        new ToolGroup("testing", "Testing the studio", "allowed", "Read the Dev test studio's test cases, save what it saw when it followed one, and write or change a case. It changes nothing else in the studio."),
        new ToolGroup("building", "Building videos", "ask", "Make a video's scenes on this Mac (voices, generated cards) and compile it, and save copies of a built video. Uses your Mac's time; an Auto-pilot page does it (the studio opens one itself if none is open)."),
        new ToolGroup("localmodels", "Models on this Mac", "ask", "Start, stop and check the voice, picture and render models on this Mac. Uses its memory."),
        new ToolGroup("instructions", "Changing your instructions, styles and guides", "ask", "Add or change your User's instructions, a project's instructions, Creation style cards and your own guides: what every agent follows. Ask me keeps a file or page from changing your rules."),
        new ToolGroup("packs", "Importing studio packs", "ask", "Import cards from a studio pack into your library. Guides, creation styles, workflows and agent instructions only when it names them, and instructions arrive switched off."),
        new ToolGroup("deleting", "Deleting (to Recently deleted)", "ask", "Move things to Recently deleted, where they can be restored: videos, scenes, pictures, templates, watermarks, movements, ideas and the rest."),
        new ToolGroup("publishing", "Publishing to Instagram and YouTube", "never", "Set captions and details, post or schedule videos to your linked accounts, and read their numbers."),
        new ToolGroup("settings", "Settings, sign-ins and backups", "never", "Change the studio's settings, sign-ins, accounts, connections, add-ons and backups."));
    /** Each group's id → its default mode (allowed, ask or never). */
    public static final Map<String, String> DEFAULTS = Collections.unmodifiableMap(defaults());

    private static Map<String, String> defaults() {
        Map<String, String> out = new LinkedHashMap<>();
        for (ToolGroup g : ALL) out.put(g.id(), g.mode());
        return out;
    }
}
