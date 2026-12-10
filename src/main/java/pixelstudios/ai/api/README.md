# What the AI package offers to others

Interfaces other packages call without depending on the code behind them.

## Classes

- `CardGeneration`: a card's "get its file from a prompt" settings: check them, save them, tell whether the card needs its file.

## Depends on

Only `util` and `http` (the layout guard test checks this).

## Used by

`catalog` (through `CatalogNeeds`); `ai.CardGenerationImpl` does the work, and `app.Main` connects the two.

## Tests

`src/test/java/pixelstudios/web/catalog/` (the generate groups).
