# Semantic search: web

The Semantic index tab's routes.

## Classes

- `IndexRoutes`: `GET /semantic-index`, `POST /semantic-index {provider?, min_score?, close_score?}` (checked),
  `POST /semantic-index/rebuild`.

## Depends on

`api`, `service` (Indexer, IndexChoices), and the studio's `ai` and `http`.

## Used by

The add-on class.

## Tests

`semantic search/test/`.
