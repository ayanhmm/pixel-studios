package pixelstudios.videos.validation;

import pixelstudios.catalog.Videos;
import pixelstudios.templates.TemplateElements;
import pixelstudios.store.Records;
import pixelstudios.catalog.Story;
import pixelstudios.catalog.Brand;
import pixelstudios.voices.ProjectVoices;
import pixelstudios.scenes.Scenes;
import pixelstudios.templates.TemplateLayerChecks;
import pixelstudios.templates.TemplateNeeds;
import pixelstudios.templates.Templates;
import pixelstudios.voices.VoiceMore;
import pixelstudios.util.U;
import pixelstudios.videos.Model;
import pixelstudios.videos.VideoBuild;
import java.util.List;
import java.util.Map;

/** Whether what is sent to change a scene can be kept. {@link #fieldsError} first; the service then strips the name
 *  and asks {@link #error}. */
public final class ClipEditValidator {
    private ClipEditValidator() {}

    /** Its crop, watermark, trim and name: the 400 message, or null. */
    public static String fieldsError(Map<String, Object> body) {
        if (body.containsKey("crop") && body.get("crop") != null) {
            String bad = Model.cropError(U.map(body.get("crop")));
            if (bad != null) return "Crop: " + bad;
        }
        String badMark = Brand.error(body.get("brand"));
        if (badMark != null) return "Watermark: " + badMark;
        String badEdit = VideoBuild.editError(body.get("edit"));
        if (badEdit != null) return "Edit: " + badEdit;
        if (body.containsKey("name")) {   // its own name (double-click it on the video's page); empty = a "Clip <n>" name again (ClipNames), never changed by moving it
            String nm = U.str(body, "name").strip();
            if (nm.length() > Scenes.MAX_NAME) return "Clip names are at most " + Scenes.MAX_NAME + " characters.";
        }
        return null;
    }

    /** Everything else, checked against its video and the scene as it is: the 400 message, or null. */
    public static String error(Map<String, Object> reel, Map<String, Object> clip, Map<String, Object> body) {
        if (body.containsKey("image_refs")) {   // the story's characters and places in this clip
            if (!(body.get("image_refs") instanceof List)) return "image_refs must be a list of ids (its characters, places and things).";
            for (Object o : U.list(body.get("image_refs"))) if (Story.item(reel, String.valueOf(o)) == null) return "No character or place '" + o + "' in this video.";
        }
        if (body.containsKey("images")) {   // this scene's own pictures, from your images: {place, characters, things}
            String bad = TemplateLayerChecks.picturesError(body.get("images"), reel);
            if (bad != null) return "Images: " + bad;
        }
        if (body.containsKey("bg")) {   // its background besides the place picture: a video, and motion over a picture
            String bad = Videos.bgError(body.get("bg"), reel);
            if (bad != null) return "BG: " + bad;
        }
        if (body.containsKey("voice_remake") && body.get("voice_remake") != null && !(body.get("voice_remake") instanceof Boolean)) return "voice_remake is true or false";
        if (body.containsKey("voice_pick")) {   // which of the project's voices speaks it: "" (the default), "same" (the scene before's), or a voice's id
            String vp = U.str(body, "voice_pick");
            if (!vp.isEmpty() && !vp.equals("same") && ProjectVoices.voicesFor(reel).stream().noneMatch(x -> U.str(x, "id").equals(vp)))
                return "voice_pick is \"\", \"same\" or one of the video's or project's voices";
        }
        String badScene = Scenes.sceneError(body);
        if (badScene == null && body.get("voice_more") != null) badScene = VoiceMore.error(body.get("voice_more"), true);   // (2026-12-08) as exported, words and all (the Voice tab uses voice-more)
        if (badScene == null) badScene = TemplateLayerChecks.tweaksError(reel, clip, body);   // its own settings for its template's parts
        if (badScene == null && body.get("elements") instanceof List) {   // (2026-12-01) its own background elements: only the video's or project's ready ones
            int i = 0;
            Map<String, Object> video = Records.effective(Records.project(reel), reel);   // its template's own elements count too (a scene may change their settings)
            String tid = body.containsKey("template") ? String.valueOf(TemplateNeeds.resolve(body.get("template"))) : U.truthy(clip, "template") ? U.str(clip, "template") : U.str(video, "template");
            List<Map<String, Object>> tplEls = U.maps(U.map(Templates.rawTemplate(tid)).get("elements"));
            for (Map<String, Object> e : U.maps(body.get("elements"))) { i++; if (!TemplateElements.ownElement(reel, e) && !TemplateElements.sameEl(tplEls, U.obj("element", TemplateNeeds.resolveBlock(Templates.ELEMENT, e.get("element")), "image", U.str(e, "image")))) { badScene = "elements: element " + i + " (" + U.str(e, "element") + ", " + (U.truthy(e, "image") ? U.str(e, "image") : "no picture") + ") isn't one of this video's or its project's ready elements (Components → Elements) or its template's: add it there first"; break; } }
        }
        if (badScene != null) return "Scene: " + badScene;
        return null;
    }
}
