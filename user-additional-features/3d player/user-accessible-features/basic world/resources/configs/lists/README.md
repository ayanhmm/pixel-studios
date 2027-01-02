# 3D lists

This add-on's lists (`3d-*.json`, one per subject), read by the studio at start with its own (`config/Lists`). The page gets them from `/lists.js`; a rendered scene carries the same ones (the 3D player's `server/service/RenderLists`). Each file's `about` says what its values mean. Names and plain values only: what each one does stays in the page, found by its id. An entry without an id or a name is left out and named in the log.
