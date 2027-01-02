package testsupport.runner;

import java.util.List;
import java.util.Map;

/** Every test group, in the order the whole suite runs them (some rely on what earlier ones made). A new group is added here
 *  and registered in its area's ...Groups class. */
public final class Order {
    private Order() {}

    public static final List<String> GROUPS = List.of(
            "clip_names_and_duplicate", "to_project", "step_names", "member_delete", "voice_more", "basics", "migration", "security", "projects", "sites",
            "pictures", "ideas", "settings", "reels", "watcher", "accounts", "instagram", "youtube", "expiry", "saving", "outline", "inbox",
            "youtube-add", "clipping", "layout", "versions", "brand", "editing", "schedule", "media", "defaults", "cuts", "limits", "story", "backup",
            "video_options", "site_usage", "usage_notes", "scenes", "templates", "openverse", "local_models", "online_models", "voice_queue", "model_setup", "model_hosts", "template_spec", "svg_images", "import", "queue",
            "project_import", "morphs", "video_import", "transparency", "videos", "commons", "nasa", "lottie", "ambientcg", "cremad", "instructions", "bin", "media_details",
            "generate", "import_gen", "rigged_pictures", "movements_catalog", "cast_and_aspects", "cast_settings", "named_voices", "deliveries", "voice_samples", "styles_and_layers", "cast_layers",
            "import_cast_and_style", "scene_sfx", "lasting_sfx", "time_marks", "cleanup", "failed_builds", "route_limits", "golden_f2", "import_fixes", "fit_fields", "script_follows", "caption_words", "move_sfx_elements",
            "card_lengths", "elements_components", "keys_actions", "compile_stall", "overlaps_crop", "compile_stuck", "faces", "moving_faces", "desk_edit", "carry",
            "camera_when", "library_tags", "scene_elements", "element_carry", "own_only", "off_screen", "cast_hide", "guides", "refused_saves",
            "examples_kept", "web_safety", "damaged_scene", "import_rules", "deep_json", "page_checks", "video_voice_and_layout",
            "voice_studio", "voice_studio_own_voices", "music_beds", "sound_recipes", "sound_suggestions", "sound_cues", "sfxr_text", "abc_tunes", "equaliser", "backing_music", "audio_bridge", "audio_bridge_cuts", "film_editor", "film_editor_review",
            "film_editor_tracks", "video_doc_voices", "variants", "variants_migrate", "faces_migrate", "addons", "publishing_addon",
            "watermarks_addon", "addons_3d", "movement_types", "tool_only", "bin_sites_and_voices", "bin_thumbnail", "bin_video_card", "delete_in_use", "delete_while_processing", "refused_video_edit", "scenes_silent", "film_freeze_frame", "film_square_corners", "rotated_video_crop", "finished_checks", "card_music",
            "film_remade_scene", "voice_followers", "voice_piece_removed", "acting_voices", "voice_hosts", "import_own_settings", "import_same_name", "import_hindi_names", "import_many_video_cards", "template_copy", "upload_while_scheduled", "delete_while_uploading", "failed_youtube_schedule", "deleted_instagram_post", "no_outside_markup", "model_queue_threads", "lost_post_answer", "cancel_requeued_build", "film_stills", "reprocess_and_thumbnail",
            "addon_start_scripts", "idea_bin_name", "bin_replaced_files", "builder_preview_cleanup", "intro_reduced_motion", "turn_axis", "video_reviews", "cover_field", "video_warnings", "one_file", "poses", "catalog_cards",
            "cover_maker", "motion_effects", "video_styles", "explainer_blocks", "ornaments", "movement_maker", "prop_maker", "sculta_prop_maker", "autopilot", "autopilot_missing_group", "autopilot_review", "autopilot_workflows", "accuracy_filter", "media_find", "queues", "cutout_clean", "autopilot_mcp", "semantic_search", "semantic_index", "search_sources", "disk_reads", "rate_limit", "unit", "help_texts", "layout_guard", "test_map");

    /**
     * Groups that need the Mac itself (its own apps or files), with why. Off a Mac (the Linux CI on GitHub, 2026-12-15)
     * they are skipped and listed at the end, not failed. A group with only some Mac-only parts keeps running and asks
     * TestEnvironment.macOnly(...) around those parts instead. None needs it today.
     */
    public static final Map<String, String> MAC_ONLY = Map.of();
}
