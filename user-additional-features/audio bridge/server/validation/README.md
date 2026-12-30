# Audio bridge: checks

## Classes

- `BeatsValidator`: beats changed by hand: in order, at least 0.1 s apart, within the sound; strong beats among them; a bar
  of 3, 4, 6, 7 or 8. Works out the tempo when none is sent.

## Depends on

`api`, `beats.StrongBeats`.

## Used by

`web/AudioBridgeRoutes`.

## Tests

`test/java/unit/AudioBridgeBeatsTest.java`, the `audio_bridge` group.
