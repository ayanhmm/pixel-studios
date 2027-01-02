# Asking models

Talks to AI models and tools, and holds what is made with their help: pictures from a prompt, background removal, scores, ideas and reviews.

## Classes

- `Generate`, `GenerateRun`: get a card's picture or video from a prompt (settings, then search or ask, download, score, keep).
- `CardGenerationImpl`: what the Catalog asks of `Generate`.
- `Cutout`: remove a picture's background (2026-12-29: and keep its cleaned version in the same variant).
- `CutoutClean`, `CutoutBackground`, `CutoutEdges` (2026-12-29): a cut-out's clean-up in plain Java, comparing it with the picture it was cut from: the background guessed from the parts removed, small enclosed gaps of it opened (never one ringed by skin: eye whites), mixed edge pixels made partly see-through with the background's colour taken out, specks removed (larger separate pieces kept). Skips gaps and edges, saying why, when the background is too close to the subject. Pictures over 3072×3072 are refused (callers scale down first).
- `CutoutVersions` (2026-12-29): a cut-out's cleaned and uncleaned files: the original it's compared with, a clean-up run on two files, keeping the cleaned file in the same variant (the uncleaned one kept beside it), going back.
- `CardPictures`: a card's picture got in its connection's waiting line (`queues`), kept beside the card until "Use it" (2026-12-29); "Paint again" or "Search again" puts it back in the line.
- `Scores`: how well a picture, sound or video matches its description.
- `Embedders`: the embedder role's question (texts in, numbers out: `POST /embed`), asked through `Models`, and its Test.
- `ModelRole`: the kinds of model (voice, timing, render, image, score, cutout…) and what each is asked; add a role here.
- `Models`: the common way to ask a model running on this Mac: find one for a role, ask it, mark it used. The models themselves are the locally hosted models add-on (`user-additional-features/locally hosted models/`, reached through `AddOns.ModelHost`); without it `Models` says "Locally hosted models cannot connect. Ask the administrator." (`NO_MODELS`).
- `Ideas`: the Idea Board's notes: the list, its previews and the search, from the `IdeaStore`.
- `JsonIdeaStore` (2027-01-02): the ideas' store (`api.IdeaStore`) on JSON files, one per idea in `user-data/work/ideas/` as before, kept in memory once read; hands out copies, with a version each.
- `IdeaFilesImpl`: where an idea's record is, for other features (`api.IdeaFiles`).
- `Reviews`: comments pinned to a time in a video.

## Depends on

`addons`, `ai.api`, `catalog`, `catalog.api`, `config`, `http`, `queues.api`, `store`, `store.dao`, `util`.

## Used by

`ai.service`, `app`, `bin.service`, `imports`, `projects.validation`, `videos`, `voices`, `web`. Add-ons: `addons.autopilot`.

## Tests

`src/test/java/pixelstudios/web/catalog/` (`GenerateTests`, `IdeasTests`, `MediaDetailsTests` for background removal and scores), `src/test/java/pixelstudios/web/videos/` (`VideoReviewsTests`) and `src/test/java/pixelstudios/web/connections/` (`LocalModelsTests` and the other `Local…Tests`; the add-on's unit test is in its `test/java/unit/`).

Sub-packages: `api` (interfaces), `validation` (checks of requests), `service` (what each request does).
