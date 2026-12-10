# Tests: imports

- `Gf2.java`: golden_f2's answers as they are collected: the ids it knows by name, taking out what changes, and comparing
- `GoldenF2Tests.java`: groups `golden_f2`
- `GoldenNewProject.java`: golden_f2 (b): a new project from JSON (POST /api/projects/import)
- `GoldenProjects.java`: golden_f2 (a): POST /api/projects
- `GoldenVideoDoc.java`: golden_f2: the video document, with every kind of mistake in it
- `GoldenVideos.java`: golden_f2 (b): importing a video into an existing one, and a new video from JSON
- `ImportCastStyleTests.java`: groups `import_cast_and_style`
- `ImportEdgeTests.java`: groups `import_own_settings`, `import_hindi_names`, `import_many_video_cards`
- `ImportMoreTests.java`: groups `import_gen`, `video_import`, `import_fixes`
- `ImportRulesTests.java`: groups `import_rules`
- `ImportTests.java`: groups `import`
