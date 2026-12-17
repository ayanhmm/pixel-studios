package pixelstudios.videos.validation;

import pixelstudios.util.Keys;
import pixelstudios.catalog.Videos;
import pixelstudios.templates.TemplateElements;
import pixelstudios.store.Records;
import pixelstudios.catalog.Story;
import pixelstudios.catalog.Brand;
import pixelstudios.catalog.CardNames;
import pixelstudios.voices.ProjectVoices;
import pixelstudios.scenes.Scenes;
import pixelstudios.templates.TemplateLayerChecks;
import pixelstudios.templates.TemplateNeeds;
import pixelstudios.templates.Templates;
import pixelstudios.voices.VoiceMore;
import pixelstudios.util.Util;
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
        if (body.containsKey(Keys.CROP) && body.get(Keys.CROP) != null) {
            String bad = Model.cropError(Util.map(body.get(Keys.CROP)));
            if (bad != null) return "Crop: " + bad;
        }
        String badMark = Brand.error(body.get(Keys.BRAND));
        if (badMark != null) return "Watermark: " + badMark;
        String badEdit = VideoBuild.editError(body.get(Keys.EDIT));
        if (badEdit != null) return "Edit: " + badEdit;
        if (body.containsKey(Keys.NAME)) {   // its own name (double-click it on the video's page); empty = a "Clip <n>" name again (ClipNames), never changed by moving it
            String nm = Util.str(body, Keys.NAME).strip();
            if (nm.length() > Scenes.MAX_NAME) return "Clip names are at most " + Scenes.MAX_NAME + " characters.";
        }
        return null;
    }

    /** Everything else, checked against its video and the scene as it is: the 400 message, or null. */
    public static String error(Map<String, Object> reel, Map<String, Object> clip, Map<String, Object> body) {
        if (body.containsKey(Keys.IMAGE_REFS)) {   // the story's characters and places in this clip
            if (!(body.get(Keys.IMAGE_REFS) instanceof List)) return "image_refs must be a list of ids (its characters, places and things).";
            for (Object o : Util.list(body.get(Keys.IMAGE_REFS))) if (Story.item(reel, String.valueOf(o)) == null) return "No character or place '" + o + "' in this video.";
        }
        if (body.containsKey(Keys.IMAGES)) {   // this scene's own pictures, from your images: {place, characters, things}
            String shared = CardNames.mapNames(reel, body.get(Keys.IMAGES));   // a card's name is read as its id (2026-12-15); a shared name is refused with the ids
            if (shared != null) return shared;
            String bad = TemplateLayerChecks.picturesError(body.get(Keys.IMAGES), reel);
            if (bad != null) return "Images: " + bad;
        }
        if (body.containsKey(Keys.BG)) {   // its background besides the place picture: a video, and motion over a picture
            String bad = Videos.bgError(body.get(Keys.BG), reel);
            if (bad != null) return "BG: " + bad;
        }
        if (body.containsKey(Keys.VOICE_REMAKE) && body.get(Keys.VOICE_REMAKE) != null && !(body.get(Keys.VOICE_REMAKE) instanceof Boolean)) return "voice_remake is true or false";
        if (body.containsKey(Keys.VOICE_PICK)) {   // which of the project's voices speaks it: "" (the default), "same" (the scene before's), or a voice's id
            String vp = Util.str(body, Keys.VOICE_PICK);
            if (!vp.isEmpty() && !vp.equals("same") && ProjectVoices.voicesFor(reel).stream().noneMatch(x -> Util.str(x, Keys.ID).equals(vp)))
                return "voice_pick is \"\", \"same\" or one of the video's or project's voices";
        }
        String badScene = Scenes.sceneError(body);
        if (badScene == null && body.get(Keys.VOICE_MORE) != null) badScene = VoiceMore.error(body.get(Keys.VOICE_MORE), true);   // (2026-12-08) as exported, words and all (the Voice tab uses voice-more)
        if (badScene == null) badScene = TemplateLayerChecks.tweaksError(reel, clip, body);   // its own settings for its template's parts
        if (badScene == null && body.get(Keys.ELEMENTS) instanceof List) {   // (2026-12-01) its own background elements: only the video's or project's ready ones
            int i = 0;
            Map<String, Object> video = Records.effective(Records.project(reel), reel);   // its template's own elements count too (a scene may change their settings)
            String tid = body.containsKey(Keys.TEMPLATE) ? String.valueOf(TemplateNeeds.resolve(body.get(Keys.TEMPLATE))) : Util.truthy(clip, Keys.TEMPLATE) ? Util.str(clip, Keys.TEMPLATE) : Util.str(video, Keys.TEMPLATE);
            List<Map<String, Object>> tplEls = Util.maps(Util.map(Templates.rawTemplate(tid)).get(Keys.ELEMENTS));
            for (Map<String, Object> e : Util.maps(body.get(Keys.ELEMENTS))) { i++; if (!TemplateElements.ownElement(reel, e) && !TemplateElements.sameEl(tplEls, Util.obj(Keys.ELEMENT, TemplateNeeds.resolveBlock(Templates.ELEMENT, e.get(Keys.ELEMENT)), Keys.IMAGE, Util.str(e, Keys.IMAGE)))) { badScene = "elements: element " + i + " (" + Util.str(e, Keys.ELEMENT) + ", " + (Util.truthy(e, Keys.IMAGE) ? Util.str(e, Keys.IMAGE) : "no picture") + ") isn't one of this video's or its project's ready elements (Components → Elements) or its template's: add it there first"; break; } }
        }
        if (badScene != null) return "Scene: " + badScene;
        return null;
    }
}
