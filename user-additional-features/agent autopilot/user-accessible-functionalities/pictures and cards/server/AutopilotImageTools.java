package pixelstudios.addons.autopilot.picturecards;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.addons.autopilot.tools.AutopilotContext;
import pixelstudios.addons.autopilot.tools.AutopilotStudioSearch;
import pixelstudios.addons.autopilot.tools.AutopilotTools;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Auto-pilot: pictures and cards (2026-12-09, owner: "all functionalities that the website provides, the agent should have option to access them").
 * One of Auto-pilot's groups of tools, in a folder of its own under the agent autopilot add-on's
 * user-accessible-functionalities/; each tool is one studio route, called as the page calls it (AutopilotTools.RoutePart).
 * Without this folder the group has no tools, and Auto-pilot's Permissions tab says to contact the app administrator.
 */
public final class AutopilotImageTools extends AutopilotTools.RoutePart {
    static final List<AutopilotTools.RouteTool> ROUTES = List.of(
        AutopilotTools.rt("change_picture", "images", "Changed the picture", "Change a Catalog picture's name, description, tags, aliases, fit or movements (moves). Every picture should have a description (what it shows) and tags (character, place or thing first).", "POST", "images/{image_id}", "image", "image_id", "string", "The Catalog picture's id", true, "fields", "object", "{name?, description?, tags?, aliases?, fit?, moves?, alerts?: {off: [kind], own: [{text}]}, only when the owner asks}", true),
        AutopilotTools.rt("remove_background", "images", "Took the background off", "Make the variant “No background” of a Catalog picture (uses a local model).", "POST", "images/{image_id}/cutout", "image", "image_id", "string", "The Catalog picture's id", true,
            "clean", "boolean", "Also clean it up: gaps in hair opened, edge softened, specks gone (the uncleaned one is kept)", false),
        // (2026-12-29) a cut-out cleaned up afterwards, at another strength, or put back as it was
        AutopilotTools.rt("clean_cutout", "images", "Cleaned up the cut-out of", "Clean up a picture's cut-out (a variant without its background) or put it back uncleaned ({variant, strength?: 0 to 100, undo?}).", "POST", "images/{image_id}/cutout/clean", "image",
            "image_id", "string", "The Catalog picture's id", true, "variant", "string", "The cut-out's variant id", true, "strength", "number", "How strongly (default 50)", false, "undo", "boolean", "Back to the uncleaned version", false),
        AutopilotTools.rt("search_open_pictures", "images", "Searched Openverse pictures for", "Search Openverse for open-licence pictures.", "GET", "openverse/images/search?q,page", null, "q", "string", "Words", true, "page", "string", "Page (1, 2…)", false),
        AutopilotTools.rt("save_open_picture", "images", "Saved an Openverse picture", "Save an Openverse picture into Catalog → Images (with its licence and credit).", "POST", "openverse/images/save", "image", "id", "string", "The Openverse id from the search", true, "fields", "object", "{name?, tags?, allow?}", false),
        AutopilotTools.rt("search_commons", "images", "Searched Wikimedia Commons for", "Search Wikimedia Commons for open-licence pictures.", "GET", "commons/search?q", null, "q", "string", "Words", true),
        AutopilotTools.rt("save_commons_picture", "images", "Saved a Commons picture", "Save a Wikimedia Commons file into the Catalog.", "POST", "commons/save", "image", "fields", "object", "What the search answered for that file (title, …)", true),
        AutopilotTools.rt("search_nasa", "images", "Searched NASA's library for", "Search NASA's free library.", "GET", "nasa/{medium}/search?q,page", null, "medium", "string", "pictures | videos", true, "q", "string", "Words", true, "page", "string", "Page (1, 2…)", false),
        AutopilotTools.rt("save_nasa", "images", "Saved from NASA's library:", "Save a result into the Catalog. Credit NASA.", "POST", "nasa/{medium}/save", null, "medium", "string", "pictures | videos", true, "id", "string", "Its id", true, "fields", "object", "{tags?; videos: quality? 360|480|720|1080, start?, length? (s)}", false),
        AutopilotTools.rt("set_video_card", "images", "Set a card of", "Add or change a video's character, place or thing card. {video_id, image_id, variant?} makes it from a Catalog picture in one call. Otherwise fields {id?, kind: character|place|thing, name, notes} and a picture or Generate settings {gen: {prompt, via, options?, tries?, on_fail?, cutout?: {via, clean?}}}; a new card with neither isn't made.", "POST", "reels/{video_id}/images", "video", "video_id", "string", "The video's id", true, "image_id", "string", "A Catalog picture's id", false, "variant", "string", "Its variant (id or name)", false, "fields", "object", "The card (optional with image_id)", false),
        AutopilotTools.rt("set_project_card", "images", "Set a card of project", "The same for a project's common cards (every video in it can use them).", "POST", "projects/{project_id}/images", "project", "project_id", "string", "The project's id", true, "image_id", "string", "A Catalog picture's id", false, "variant", "string", "Its variant (id or name)", false, "fields", "object", "The card (optional with image_id)", false),
        AutopilotTools.rt("card_from_picture", "images", "Gave a card a Catalog picture:", "Give a video's card a Catalog picture (and a variant).", "POST", "reels/{video_id}/images/{card_id}/image?from_image,variant", "video", "video_id", "string", "The video's id", true, "card_id", "string", "The card's id", true, "from_image", "string", "The Catalog picture's id", true, "variant", "string", "A variant id or name", false),
        AutopilotTools.rt("project_card_from_picture", "images", "Gave a project card a Catalog picture:", "Give a project's card a Catalog picture (and a variant).", "POST", "projects/{project_id}/images/{card_id}/image?from_image,variant", "project", "project_id", "string", "The project's id", true, "card_id", "string", "The card's id", true, "from_image", "string", "The Catalog picture's id", true, "variant", "string", "A variant id or name", false),
        AutopilotTools.rt("set_video_video_card", "images", "Set a video card of", "Add or change a video's moving-background card (a scene's bg.video names its id, v-…): {id?, name, notes?, video?: a Catalog video id, gen?}. To make one from a Catalog video in one step send {from_video: <Catalog video id>}: name, notes (its description) and the video are filled in; what you send as well stays; on an existing card only blanks are filled.", "POST", "reels/{video_id}/videos", "video", "video_id", "string", "The video's id", true, "fields", "object", "The video card", true),
        AutopilotTools.rt("set_project_video_card", "images", "Set a video card of project", "The same for a project's common video cards; from_video works here too.", "POST", "projects/{project_id}/videos", "project", "project_id", "string", "The project's id", true, "fields", "object", "The video card", true),
        AutopilotTools.rt("generate_video_card", "images", "Generated the video card", "Generate a video card's video now from its Generate settings.", "POST", "reels/{video_id}/videos/{card_id}/generate", "video", "video_id", "string", "The video's id", true, "card_id", "string", "The card's id (v-…)", true),
        AutopilotTools.rt("change_catalog_video", "images", "Changed the Catalog video", "Change a Catalog video's details: {name?, description?, tags?, aliases?, source?, alerts?: {off: [kind], own: [{text}]}, only when the owner asks}.", "POST", "videos/{catalog_video_id}", "catalog video", "catalog_video_id", "string", "The Catalog video's id", true, "fields", "object", "The details to change", true),
        AutopilotTools.rt("generate_card", "images", "Generated the card", "Generate a video card's picture now from its Generate settings.", "POST", "reels/{video_id}/images/{card_id}/generate", "video", "video_id", "string", "The video's id", true, "card_id", "string", "The card's id", true));
    @Override public List<AutopilotTools.RouteTool> routes() { return ROUTES; }

    @Override public AutopilotTools.Out run(AutopilotContext ctx, String name, Map<String, Object> a) throws IOException {
        if (name.equals("set_video_card") || name.equals("set_project_card")) {
            String no = oneCall(a);
            if (no != null) return AutopilotTools.Out.err(no);
        }
        return super.run(ctx, name, a);
    }

    /**
     * (2026-12-17, owner: found picture to card in one call, no empty cards) image_id (or from_image) and variant given beside
     * fields go into the card as from_image and variant, so one call makes the card from a Catalog picture. A new card
     * (no id) with no picture and no Generate settings isn't made: it would be an empty box in the video. The answer then
     * names close Catalog pictures, when the search finds any.
     */
    static String oneCall(Map<String, Object> a) throws IOException {
        Map<String, Object> fields = new LinkedHashMap<>(Util.map(a.get(AutopilotKeys.FIELDS)));
        for (String k : List.of(Keys.IMAGE_ID, Keys.FROM_IMAGE)) {
            String v = Util.str(a, k).strip();
            a.remove(k);
            if (!v.isEmpty() && Util.str(fields, Keys.FROM_IMAGE).isBlank()) fields.put(Keys.FROM_IMAGE, v);
        }
        if (!Util.str(a, Keys.VARIANT).isBlank()) { if (Util.str(fields, Keys.VARIANT).isBlank()) fields.put(Keys.VARIANT, Util.str(a, Keys.VARIANT).strip()); a.remove(Keys.VARIANT); }
        a.put(AutopilotKeys.FIELDS, fields);
        boolean isNew = Util.str(fields, Keys.ID).isBlank();
        boolean picture = !Util.str(fields, Keys.FROM_IMAGE).isBlank() || !Util.str(fields, Keys.LIBRARY).isBlank() || !Util.str(fields, Keys.FILE).isBlank();
        boolean gen = !Util.map(fields.get(Keys.GEN)).isEmpty() && !Util.str(Util.map(fields.get(Keys.GEN)), Keys.PROMPT).isBlank();
        if (!isNew || picture || gen) return null;
        String about = (Util.str(fields, Keys.NAME) + " " + Util.str(fields, Keys.NOTES)).strip();
        String close = about.isEmpty() ? "" : AutopilotStudioSearch.find(about, "images", 3);
        boolean found = close.contains("- [");
        return "No card made: a new card needs a picture or Generate settings, or it shows as an empty box in the video. "
                + "Give image_id (a Catalog picture), or fields.gen {prompt, via} to generate one."
                + (found ? " Close Catalog pictures for “" + Util.cut(about, 60) + "”:\n" + close : "");
    }
}
