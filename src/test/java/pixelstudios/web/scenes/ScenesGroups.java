package pixelstudios.web.scenes;

import testsupport.helpers.Group;

import java.util.Map;

/** The scenes groups. */
public final class ScenesGroups {
    private ScenesGroups() {}

    public static void register(Map<String, Group> groups) {
        groups.put("scenes", ScenesTests::scenes);
        groups.put("script_follows", ScriptFollowsTests::scriptFollows);
        groups.put("caption_words", CaptionWordsTests::captionWords);
        groups.put("move_sfx_elements", MoveSfxTests::moveSfxElements);
        groups.put("elements_components", ElementsComponentsTests::elementsComponents);
        groups.put("keys_actions", KeysActionsTests::keysActions);
        groups.put("faces", FacesTests::faces);
        groups.put("moving_faces", MovingFacesTests::movingFaces);
        groups.put("desk_edit", SceneDetailTests::deskEdit);
        groups.put("carry", SceneDetailTests::carry);
        groups.put("camera_when", SceneDetailTests::cameraWhen);
        groups.put("scene_elements", SceneDetailTests::sceneElements);
        groups.put("element_carry", SceneDetailTests::elementCarry);
        groups.put("own_only", OwnOnlyTests::ownOnly);
        groups.put("off_screen", OwnOnlyTests::offScreen);
        groups.put("cast_hide", OwnOnlyTests::castHide);
        groups.put("damaged_scene", RestartTests::damagedScene);
        groups.put("faces_migrate", RestartTests::facesMigrate);
        groups.put("turn_axis", TurnAxisTests::turnAxis);
        groups.put("scene_sfx", SceneSfxTests::sceneSfx);
        groups.put("lasting_sfx", LastingSfxTests::lastingSfx);
        groups.put("time_marks", TimeMarksTests::timeMarks);   // (2026-12-30) a scene's named marks and a sound's rhythm
    }
}
