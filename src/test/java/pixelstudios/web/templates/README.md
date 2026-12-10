# API tests: templates

Tests scene templates, casts, poses and movements.

## Classes

- `TemplatesGroups`: registers this folder's groups.
- `TemplatesTests`, `TemplateUse`: group `templates`.
- `SpecMorphTests`: groups `template_spec`, `morphs`.
- `CastTests`: groups `cast_and_aspects`, `cast_settings`, `cast_layers`.
- `MovementTypesTests`, `PosesTests`: groups `movement_types`, `poses`.
- `StylesLayersTests`, `TemplateCopyTests`, `RefusedSaveTests`: groups `styles_and_layers`, `template_copy`, `refused_saves`.

## Depends on

`testsupport.helpers`, `web.catalog`.

## Used by

`testsupport.runner`.

## Tests

These are API tests. Run one group with `src/test/run.sh <group>`.
