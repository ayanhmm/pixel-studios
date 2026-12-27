# Scene templates

Ready-made looks for scenes the studio makes itself, shared by every project. A template is built from blocks (layout, background, movement, captions, camera, transition, sound). The built-in ones are in `src/main/resources/templates/`, one file each (its README gives the shapes).

## Classes

- `Templates`: the way in; loading and finding templates and blocks.
- `TemplateScene`: a scene's template fields.
- `TemplateSpec`: the instructions text saying what to make.
- `TemplateNeeds`: names, and what a template needs.
- `CameraMoves`: a scene's one camera setting: a default move given to new scenes, and the move's words in a site's prompt.
- `TemplateElements`: checking and describing elements and sound effects.
- `TemplateLayerChecks`, `TemplateSettingsChecks`: checks of pictures, layers and settings.
- `MemberMoments`: a character or thing timed on a moment: its way in, way out and path, and parts of its picture that go or appear.
- `TemplateMembers`: removing a character or thing wherever it is used.
- `Facing`: which way a picture faces in a scene.

## Depends on

`catalog`, `config`, `store`, `store.dao`, `templates.api`, `util`.

## Used by

`app`, `bin.service`, `imports`, `projects`, `scenes`, `scenes.validation`, `templates.service`, `templates.validation`, `videos.service`, `videos.validation`, `web`. Add-ons: `addons.autopilot`.

## Tests

Unit tests: `src/test/java/pixelstudios/templates/`. API tests: `src/test/java/pixelstudios/web/templates/`.

Sub-packages: `api` (what can be done with templates), `validation` (checks of requests), `service` (saving, tagging and removing).
