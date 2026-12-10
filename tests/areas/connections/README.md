# Tests: connections

- `LocalEntriesTests.java`: local_models: the renderer, background remover and web page entries, idle stop, and entries as sites
- `LocalHeardTests.java`: local_models: the word-timing service, voiceovers timed by what it heard, and a voice card's effects
- `LocalMixTests.java`: local_models: the voices in built videos (volume, loudness, background music) and the project's emotions
- `LocalModelsTests.java`: groups `local_models`
- `LocalQueueTests.java`: local_models: a scene made while a video builds waits in the build queue, and one being made can be stopped
- `LocalRun.java`: What the parts of local_models share: the models it added, and the video whose scenes they make
- `LocalScenesTests.java`: local_models: scenes made on this Mac by the local renderer (watermarks, background video, 3D models)
- `LocalVoiceTests.java`: local_models: a scene's voice made by the voice model (the volume and the final mix are in LocalMixTests)
- `ModelQueueTests.java`: groups `model_queue_threads`
- `SiteUsageTests.java`: groups `site_usage`
- `SitesTests.java`: groups `sites`
