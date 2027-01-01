# What the AI package offers

Interfaces that the routes call without depending on the code behind them.

## Classes

- `CutoutService`, `ScoreService`, `GenerateService`: remove background (and its clean-up, 2026-12-29), accuracy score, a card's file from a prompt.
- `CardQueueService`: a card's picture in its waiting line: queue it, use the one ready, get it again, queue a video's missing pictures (2026-12-29).
- `ReviewService`, `IdeaService`: a video's reviews, the Idea Board.
- `IdeaFiles`: where an idea's record is on disk, for Recently deleted and backups only.
- `IdeaStore` (2027-01-02): where the ideas are kept: `all`, `one`, `add`, `save` (refused when it changed meanwhile), `remove`, `reread`. No file paths; what it gives back is a copy. Everyone asks it, not `Store`.
- `AiKeys`: names of the saved and sent fields only `ai` uses.

## Depends on

`http`. An `api` package may use only `util` and `http`; the `layout_guard` test checks this.

## Used by

`ai`, `ai.service`, `app`, `bin.service`, `web`.

## Tests

`src/test/java/pixelstudios/web/catalog/` (`GenerateTests`, `IdeasTests`, `MediaDetailsTests` for background removal and scores), `src/test/java/pixelstudios/web/videos/` (`VideoReviewsTests`) and `src/test/java/pixelstudios/web/connections/` (`LocalModelsTests` and the other `Local…Tests`).
