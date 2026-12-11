# What the AI package offers

Interfaces that the routes call without depending on the code behind them.

## Classes

- `CutoutService`, `ScoreService`, `GenerateService`: remove background, accuracy score, a card's file from a prompt.
- `ReviewService`, `IdeaService`: a video's reviews, the Idea Board.
- `LocalModelService`: tools and models hosted on this Mac.
- `IdeaFiles`: where an idea's record is on disk, for other features.
- `AiKeys`: names of the saved and sent fields only `ai` uses.

## Depends on

`http`. An `api` package may use only `util` and `http`; the `layout_guard` test checks this.

## Used by

`ai`, `ai.service`, `app`, `bin.service`, `web`.

## Tests

`src/test/java/pixelstudios/web/catalog/` (`GenerateTests`, `IdeasTests`, `MediaDetailsTests` for background removal and scores), `src/test/java/pixelstudios/web/videos/` (`VideoReviewsTests`) and `src/test/java/pixelstudios/web/connections/` (`LocalModelsTests` and the other `Local…Tests`).
