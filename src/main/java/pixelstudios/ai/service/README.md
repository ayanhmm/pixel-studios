# What the AI routes do

The work behind each interface in `ai.api`.

## Classes

- `CutoutServiceImpl`: remove background.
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
