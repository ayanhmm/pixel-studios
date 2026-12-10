# What is done with templates

Saving, tagging and removing the owner's templates and blocks, behind the interface in `templates.api`.

## Classes

- `TemplateServiceImpl`: tags, saving a block, deleting a block or template.
- `TemplateSaving`: saving a template (new, copied or changed).

## Depends on

`templates`, `templates.api`, `templates.validation`, `catalog`, `store`, `http`, `util`.

## Used by

`web.TemplateRoutes` (through `templates.api.TemplateService`); `app.Main` connects the two.

## Tests

`src/test/java/pixelstudios/web/`: the template groups.
