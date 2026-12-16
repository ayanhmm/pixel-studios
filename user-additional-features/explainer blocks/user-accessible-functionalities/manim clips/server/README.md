# server

`ManimClipsAddOn` hands its routes to `web/ManimRoutes`; `service/ManimClips` makes a clip (one at a time, stopped after
5 minutes; converted and added to Catalog → Videos, tagged manim) and says whether Manim is set up here.
Depends on: the studio's `Videos`, `Store`, `AddOns.folder` (for `host/`). Used by: the block's page script.
