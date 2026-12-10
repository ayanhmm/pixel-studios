# What the videos package offers to others

Interfaces and request records of videos.

## Classes

- `ClipViews`: a scene as the page is told about it.
- `ProgressReport`: what the page says about a video it is getting ready to build.

## Depends on

Only `util` and `http` (the layout guard test checks this).

## Used by

`voices` (through `VoicesNeeds`), `videos.validation` and `web`.

## Tests

`tests/areas/voices/` and `tests/areas/builds/`.
