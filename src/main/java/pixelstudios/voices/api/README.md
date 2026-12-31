# What the voice routes ask of others

The interface the voice package owns and another feature answers, so voices never depends on that feature.

## Classes

- `ClipViews`: a scene as the page is told about it, for the voice routes that answer with one. `videos.ClipViewsImpl` answers it; `app.Main` sets it through `voices.VoicesNeeds`.
- `DeliverySampler`: speaks a sample of a dialogue delivery. `voices.DeliverySample` answers it; `web.DeliveryRoutes` calls it.
- `VoiceSampleService`: saves and deletes voice samples. `voices.VoiceSampleSaving` answers it; `web.VoiceSampleRoutes` calls it.

## Depends on

Nothing in the studio. An `api` package may use only `util` and `http`; the `layout_guard` test checks this.

## Used by

`videos`, `voices`.

## Tests

No tests of its own (an interface). Covered by `src/test/java/pixelstudios/web/voices/`.
