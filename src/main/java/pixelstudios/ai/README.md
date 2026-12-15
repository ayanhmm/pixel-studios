# Asking models

Talks to AI models and tools, and holds what is made with their help: pictures from a prompt, background removal, scores, ideas and reviews.

## Classes

- `Generate`, `GenerateRun`: get a card's picture or video from a prompt (settings, then search or ask, download, score, keep).
- `CardGenerationImpl`: what the Catalog asks of `Generate`.
- `Cutout`: remove a picture's background.
- `Scores`: how well a picture, sound or video matches its description.
- `LocalModels`: tools and models running on this Mac.
- `Embedders`: a locally hosted model with the role embedder: texts in, numbers out (`POST /embed`), and its Test.
- `ModelRunner`: starts, stops and checks a model.
- `ModelTests`: the Test button for a model.
- `Ideas`: the Idea Board's notes.
- `IdeaFilesImpl`: where an idea's record is, for other features (`api.IdeaFiles`).
- `Reviews`: comments pinned to a time in a video.

## Depends on

`addons`, `ai.api`, `catalog`, `catalog.api`, `config`, `http`, `store`, `store.dao`, `util`.

## Used by

`ai.service`, `app`, `bin.service`, `imports`, `projects.validation`, `videos`, `voices`, `web`. Add-ons: `addons.autopilot`.

## Tests

`src/test/java/pixelstudios/web/catalog/` (`GenerateTests`, `IdeasTests`, `MediaDetailsTests` for background removal and scores), `src/test/java/pixelstudios/web/videos/` (`VideoReviewsTests`) and `src/test/java/pixelstudios/web/connections/` (`LocalModelsTests` and the other `Local…Tests`).

Sub-packages: `api` (interfaces), `validation` (checks of requests), `service` (what each request does).
