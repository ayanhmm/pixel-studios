# Auto-pilot: blocky 3d art

Auto-pilot's "Blocky 3D art" tools: it lists what the Blocky prop maker and world maker can make (`list_blocky_options`, read from the Blocky world maker add-on's `catalog/blocky-catalog.json`), and makes blocky props, worlds and characters (`make_blocky_prop`, `make_blocky_world`, `make_blocky_character`). A world may ask for `flight {move, seconds}`: a camera flight recorded as a video in Catalog → Videos (the job's report gives the picture's id and the video's). A character takes `kind, look, colors, hairStyle, slim` (a toy, 2026-12-26, also `face, hat, shirt, trousers, back`; the words are in the catalog's `characters.types.toy.choices`) and `pictures` (the owner's own pictures, by Catalog id, placed on the clothes or body: custom characters). Making is a page job (the picture is drawn by the studio's own page, with WebGL), like the 3D props.

A folder taken away takes its tools with it: Auto-pilot isn't offered them, and Settings → Permissions lists the group under Not available. Without the Blocky world maker add-on the group is listed as needing it.

## Classes

- `AutopilotBlockyTools`: its tools (`AutopilotTools.Part`) and the checks of a recipe's values and a character's kind, look, colours and pictures against the catalog (a world's are `tools.WorldChoices`).

## Over MCP

The group is offered over MCP (the listing works); making is a page job, which MCP can't reach, so a make call answers with what to ask the owner (the same as the 3D props).

## Keeping the catalog true

`catalog/blocky-catalog.json` (in the Blocky world maker add-on) lists every prop recipe (id, group, name, sliders and choices), every world choice, the camera flights and the character kinds, looks, colours and body places. A page check (`src/test/frontend/selftest/blocky-makers.js`) compares it with the recipes and choices the page has, so adding a recipe or a land without adding it there fails the test.
