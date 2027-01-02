# Locally hosted models: config files

`lists/model-roles.json` (2027-01-02): what a model on this Mac does, as Connections shows it. Each role's `name` and `picture` (a
line icon, `static/js/ui/line-icons.js`) in the order of the "What it does" list; `shown_as_other`: the studio's roles this page still
shows as Other; `new_model_role`: the role a new model gets, by the Connections section it is added from. The role ids are the
studio's (`src/main/java/pixelstudios/ai/ModelRole.java`); `ModelRolesTest` checks the two match.

Read at start with the studio's config files. Restart Pixel Studios after a change. The shapes: `src/main/resources/configs/lists/README.md`.
