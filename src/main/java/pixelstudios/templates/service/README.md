# What is done with templates

Saving, tagging and removing the owner's templates and blocks.

## Classes

- `TemplateServiceImpl`: tags, saving a block, deleting a block or template.
- `TemplateSaving`: saving a template (new, copied or changed).

## Depends on

`catalog`, `http`, `store`, `templates`, `templates.api`, `templates.validation`, `util`.

## Used by

`app`. `web.TemplateRoutes` reaches it through `templates.api.TemplateService`.

## Tests

No unit tests of its own. API tests: `src/test/java/pixelstudios/web/templates/`.
