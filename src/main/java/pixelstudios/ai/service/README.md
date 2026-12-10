# What is done for the AI routes

The work behind each interface in `ai.api`.

## Classes

- `CutoutServiceImpl`: Remove background.
- `ScoreServiceImpl`: Accuracy score.
- `GenerateServiceImpl`: a card's file got from a prompt.
- `ReviewServiceImpl`: a video's reviews and their comments.
- `IdeaServiceImpl`: ideas and their pictures.
- `LocalModelServiceImpl`: the entries of locally hosted models, and starting, stopping and testing them.

## Depends on

`ai`, `ai.api`, `ai.validation`, `catalog`, `store`, `store.dao`, `config`, `http`, `util`.

## Used by

`app.Main` (which gives each to its routes in `web`).

## Tests

`src/test/java/pixelstudios/web/`: the groups for cut-outs, scores, generating, reviews, ideas and local models.
