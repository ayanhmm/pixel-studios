# What the AI package offers to others

Interfaces other packages, and the routes, call without depending on the code behind them.

## Classes

- `CardGeneration`: a card's "get its file from a prompt" settings: check them, save them, tell whether the card needs its file.
- `CutoutService`, `ScoreService`, `GenerateService`: Remove background, Accuracy score, a card's file from a prompt.
- `ReviewService`, `IdeaService`: a video's reviews, the Idea Board.
- `LocalModelService`: locally hosted tools and models.

## Depends on

Only `util` and `http` (the layout guard test checks this).

## Used by

`catalog` (through `CatalogNeeds`; `ai.CardGenerationImpl` does the work) and `web` (`ai.service` does the work);
`app.Main` connects them.

## Tests

`src/test/java/pixelstudios/web/catalog/` (the generate groups).
