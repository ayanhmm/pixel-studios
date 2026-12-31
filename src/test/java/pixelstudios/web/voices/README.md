# API tests: voices

Tests scene voices.

## Classes

- `VoicesGroups`: registers this folder's groups.
- `VoicesTests`: groups `voice_more`, `video_doc_voices`.
- `NamedVoicesTests`: group `named_voices`.
- `DeliveriesTests`: group `deliveries`.
- `VoiceSamplesTests`: group `voice_samples`.
- `VoiceChangeTests`: groups `voice_followers`, `voice_piece_removed`.
- `ActingVoicesTests`: group `acting_voices` (voice models that act: what the studio sends them, and what it leaves out).
- `VoiceHostTests`: group `voice_hosts` (the Qwen3-TTS and Indic-Mio hosts, their model replaced by a stand-in).

## Depends on

`testsupport.helpers`.

## Used by

`testsupport.runner`.

## Tests

These are API tests. Run one group with `src/test/run.sh <group>`.
