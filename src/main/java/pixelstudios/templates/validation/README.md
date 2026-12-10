# Checks for saving a template

Checks a request to save a template or block. The checks of its settings, layers and parts are in `templates`.

## Classes

- `TemplateBodyValidator`: whether a block's name, and a template's name, slots, note and own parts, can be kept.

## Depends on

`catalog`, `templates`, `templates.api`, `util`.

## Used by

`templates.service`.

## Tests

No unit tests of its own. API tests: `src/test/java/pixelstudios/web/templates/`.
