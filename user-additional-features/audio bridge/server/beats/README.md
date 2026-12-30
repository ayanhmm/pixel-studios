# Audio bridge: finding beats

Pure functions, each tested on made-up songs, and one class that runs ffmpeg.

## Classes

- `Spectrum`: a small fast Fourier transform and a Hann window.
- `OnsetStrength`: fed one sample at a time; the rises in each band from frame to frame (all bands, and below 200 Hz).
- `TempoEstimate`: the tempo by autocorrelation, weighted towards 120 beats a minute.
- `BeatTracker`: beats by dynamic programming (Ellis 2007).
- `StrongBeats`: which place in the bar is strong; the bar sizes allowed (3, 4, 6, 7, 8).
- `BeatFinder`: puts them together, says how sure it is or that there's no steady beat; beats from a known rhythm.
- `SongStream`: ffmpeg streaming one channel at 11,025 samples a second into the above, with Cancel; the wave to draw.

## Depends on

Java's standard library; ffmpeg for `SongStream` only.

## Used by

`service/BeatJobs`, `web/AudioBridgeRoutes`.

## Tests

`test/java/unit/AudioBridgeBeatsTest.java`, and the `audio_bridge` group (through ffmpeg).
