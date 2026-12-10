package runner;

import java.util.List;

/** Every test group, in the order the whole suite runs them (some rely on what earlier ones made). A new group is added here
 *  and registered in its area's ...Groups class. */
public final class Order {
    private Order() {}

    public static final List<String> GROUPS = List.of(
            "clips_dec8", "to_project", "step_names", "member_delete", "voice_more", "basics", "migration", "security", "projects", "sites",
            "pictures", "ideas", "settings", "reels", "watcher", "accounts", "instagram", "youtube", "expiry", "saving", "outline", "inbox",
            "youtube-add", "clipping", "layout", "versions", "brand", "editing", "schedule", "media", "defaults", "cuts", "limits", "story", "backup",
            "round4", "round5", "scenes", "templates", "openverse", "local_models", "template_spec", "svg_images", "import", "queue",
            "project_import", "morphs", "video_import", "transparency", "videos", "commons", "lottie", "instructions", "bin", "media_details",
            "generate", "import_gen", "round_1130", "round_1130b", "round_1130c", "round_1130d", "round_1130e", "round_1130f", "round_1130g",
            "round_1130h", "round_1130i", "cleanup", "failed_builds", "route_limits", "golden_f2", "import_fixes", "fit_fields", "move_sfx_elements",
            "card_lengths", "elements_components", "keys_actions", "compile_stall", "overlaps_crop", "compile_stuck", "faces", "moving_faces", "desk_edit", "carry",
            "camera_when", "library_tags", "scene_elements", "element_carry", "own_only", "off_screen", "cast_hide", "guides", "review_fixes",
            "examples_kept", "review_fixes_2", "damaged_scene", "review_fixes_3", "review_fixes_4", "page_checks", "studio_requests_dec2",
            "voice_studio", "voice_studio_dec8", "music_beds", "sound_recipes", "sfxr_text", "abc_tunes", "film_editor", "film_editor_review",
            "film_editor_tracks", "video_doc_voices", "variants", "variants_migrate", "faces_migrate", "addons", "publishing_addon",
            "watermarks_addon", "addons_3d", "movement_types", "tool_only", "rv7", "rv8", "rv9", "rv10", "rv11", "rv12", "rv15", "rv17", "rv18",
            "rv19", "rv21", "rv22", "rv24", "rv25", "rv26", "rv27", "rv28", "rv29", "rv30", "rv31", "rv32", "rv44", "rv47", "rv48", "rv49", "rv50",
            "rv50_start", "rv51", "rv_more", "rv_previews", "rv_intro", "turn_axis", "video_reviews", "cover_field", "one_file", "poses",
            "cover_maker", "movement_maker", "prop_maker", "sculta_prop_maker", "autopilot", "autopilot_missing_group", "test_map");
}
