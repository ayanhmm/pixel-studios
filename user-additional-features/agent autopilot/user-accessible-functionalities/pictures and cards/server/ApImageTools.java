package pixelstudios.addons.autopilot.picturecards;

import pixelstudios.addons.autopilot.tools.ApTools;
import java.util.List;

/**
 * Auto-pilot: pictures and cards (2026-12-09, owner: "all functionalities that the website provides, the agent should have option to access them").
 * One of Auto-pilot's groups of tools, in a folder of its own under the agent autopilot add-on's
 * user-accessible-functionalities/; each tool is one studio route, called as the page calls it (ApTools.RoutePart).
 * Without this folder the group has no tools, and Auto-pilot's Permissions tab says to contact the app administrator.
 */
public final class ApImageTools extends ApTools.RoutePart {
    static final List<ApTools.RouteTool> ROUTES = List.of(
        ApTools.rt("change_picture", "images", "Changed the picture", "Change a Catalog picture's name, description, tags, aliases, fit or movements (moves). Every picture should have a description (what it shows) and tags (character, place or thing first).", "POST", "images/{image_id}", "image", "image_id", "string", "The Catalog picture's id", true, "fields", "object", "{name?, description?, tags?, aliases?, fit?, moves?}", true),
        ApTools.rt("remove_background", "images", "Took the background off", "Make the variant “No background” of a Catalog picture (uses a local model).", "POST", "images/{image_id}/cutout", "image", "image_id", "string", "The Catalog picture's id", true),
        ApTools.rt("search_open_pictures", "images", "Searched Openverse pictures for", "Search Openverse for open-licence pictures.", "GET", "openverse/images/search?q,page", null, "q", "string", "Words", true, "page", "string", "Page (1, 2…)", false),
        ApTools.rt("save_open_picture", "images", "Saved an Openverse picture", "Save an Openverse picture into Catalog → Images (with its licence and credit).", "POST", "openverse/images/save", "image", "id", "string", "The Openverse id from the search", true, "fields", "object", "{name?, tags?, allow?}", false),
        ApTools.rt("search_commons", "images", "Searched Wikimedia Commons for", "Search Wikimedia Commons for open-licence pictures.", "GET", "commons/search?q", null, "q", "string", "Words", true),
        ApTools.rt("save_commons_picture", "images", "Saved a Commons picture", "Save a Wikimedia Commons file into the Catalog.", "POST", "commons/save", "image", "fields", "object", "What the search answered for that file (title, …)", true),
        ApTools.rt("set_video_card", "images", "Set a card of", "Add or change a video's character, place or thing card: {id?, kind: character|place|thing, name, notes} or its Generate settings {id, gen: {prompt, via, options?, tries?, on_fail?, cutout?}}. To make a card from a Catalog picture in one step send {from_image: <image id>, variant?}: name, kind, notes (the picture's description) and the picture are filled in; anything you send as well stays.", "POST", "reels/{video_id}/images", "video", "video_id", "string", "The video's id", true, "fields", "object", "The card", true),
        ApTools.rt("set_project_card", "images", "Set a card of project", "The same for a project's common cards (every video in it can use them); from_image works here too.", "POST", "projects/{project_id}/images", "project", "project_id", "string", "The project's id", true, "fields", "object", "The card", true),
        ApTools.rt("card_from_picture", "images", "Gave a card a Catalog picture:", "Give a video's card a Catalog picture (and a variant).", "POST", "reels/{video_id}/images/{card_id}/image?from_image,variant", "video", "video_id", "string", "The video's id", true, "card_id", "string", "The card's id", true, "from_image", "string", "The Catalog picture's id", true, "variant", "string", "A variant id or name", false),
        ApTools.rt("project_card_from_picture", "images", "Gave a project card a Catalog picture:", "Give a project's card a Catalog picture (and a variant).", "POST", "projects/{project_id}/images/{card_id}/image?from_image,variant", "project", "project_id", "string", "The project's id", true, "card_id", "string", "The card's id", true, "from_image", "string", "The Catalog picture's id", true, "variant", "string", "A variant id or name", false),
        ApTools.rt("generate_card", "images", "Generated the card", "Generate a video card's picture now from its Generate settings.", "POST", "reels/{video_id}/images/{card_id}/generate", "video", "video_id", "string", "The video's id", true, "card_id", "string", "The card's id", true));
    @Override public List<ApTools.RouteTool> routes() { return ROUTES; }
}
