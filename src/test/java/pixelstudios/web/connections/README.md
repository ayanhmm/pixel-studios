# API tests: connections

Tests outside sites and locally hosted models.

## Classes

- `ConnectionsGroups`: registers this folder's groups.
- `SitesTests`, `SiteUsageTests`: groups `sites`, `site_usage`.
- `UsageNotesTests`: group `usage_notes`: built-in notes everywhere, the owner's own, and the built-in ones back.
- `ModelQueueTests`: group `model_queue_threads`.
- `ModelHostTests`: group `model_hosts`: the BiRefNet lite, CLIP, DNSMOS, EmbeddingGemma and DreamShaper hosts' own
  `serve.py` with a stand-in model, their Memory and other settings, and every local model's settings.
- `OnlineModelsTests`: group `online_models`: Gemini voices against a stand-in. Its part `OwnOnlineModelsTests` (2027-01-01): any other online model, against `FakeOnline`, in both request formats.
- `LocalModelsTests`: group `local_models`. Its parts:
  - `LocalEntriesTests`: renderer, background remover, scorer and web page entries, idle stop, entries as sites.
  - `LocalScenesTests`: scenes made by the local renderer.
  - `LocalVoiceTests`, `LocalMixTests`: voices from the voice model, and how they sound in built videos.
  - `LocalHeardTests`: word timing and voice effects.
  - `LocalQueueTests`: scenes waiting in the build queue.
  - `LocalRun`: what the parts share.

## Depends on

`testsupport.helpers`.

## Used by

`testsupport.runner`.

## Tests

These are API tests. Run one group with `src/test/run.sh <group>`.
