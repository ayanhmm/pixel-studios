# What the AI routes do

The work behind each interface in `ai.api`.

## Classes

- `CutoutServiceImpl`: remove background (with the optional clean-up).
- `CutoutCleanups` (2026-12-29): `/images/<id>/cutout/clean`: a look at a clean-up, saving it, going back to the uncleaned version; `/cutout/brushed`: one finished by hand (Erase and Bring back).
- `ScoreServiceImpl`: accuracy score.
- `GenerateServiceImpl`: a card's file got from a prompt.
- `CardQueueServiceImpl`: `ai.CardPictures` as `ai.api.CardQueueService`.
- `ReviewServiceImpl`: a video's reviews and their comments.
- `IdeaServiceImpl`: ideas and their pictures.

## Depends on

`ai`, `ai.api`, `ai.validation`, `catalog`, `config`, `http`, `store`, `store.dao`, `util`.

## Used by

`app`. `app.Main` gives each service to its routes in `web`.

## Tests

`src/test/java/pixelstudios/web/catalog/` (`GenerateTests`, `IdeasTests`, `MediaDetailsTests` for background removal and scores), `src/test/java/pixelstudios/web/videos/` (`VideoReviewsTests`) and `src/test/java/pixelstudios/web/connections/` (`LocalModelsTests` and the other `Local…Tests`).
