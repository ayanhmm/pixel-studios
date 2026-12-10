package addontests.filmeditor;

import testsupport.helpers.Group;

import java.util.Map;

/** The filmeditor groups. */
public final class FilmEditorGroups {
    private FilmEditorGroups() {}

    public static void register(Map<String, Group> groups) {
        groups.put("film_freeze_frame", FilmEditorEditTests::filmFreezeFrame);
        groups.put("film_square_corners", FilmEditorEditTests::filmSquareCorners);
        groups.put("film_remade_scene", FilmEditorEditTests::filmRemadeScene);
        groups.put("film_stills", FilmEditorEditTests::filmStills);
        groups.put("film_editor", FilmEditorTests::filmEditor);
        groups.put("film_editor_review", FilmEditorReviewTests::filmEditorReview);
        groups.put("film_editor_tracks", FilmEditorTracksTests::filmEditorTracks);
    }
}
