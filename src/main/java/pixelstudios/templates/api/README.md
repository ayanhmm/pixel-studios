# What templates offer

The interface of what can be done with the owner's templates.

## Classes

- `TemplateService`: saving, tagging and removing templates and blocks.
- `TemplateKeys`: names of the saved and sent fields only `templates` uses.

## Depends on

`http`. An `api` package may use only `util` and `http`; the `layout_guard` test checks this.

## Used by

`templates`, `templates.service`, `templates.validation`, `web`.

## Tests

No unit tests of its own. API tests: `src/test/java/pixelstudios/web/templates/`.
