# Audio bridge: kept beats

## Classes

- `BeatStore`: one file per sound in `user-data/audio-bridge/beats/`: read, write, delete, and the list of sounds with beats.

## Depends on

The studio's `config`, `store.StoreFiles`.

## Used by

`service/BeatJobs`, `web/AudioBridgeRoutes`, `AudioBridgeAddOn` (its backup folder and the list for the page).

## Tests

The `audio_bridge` group.
