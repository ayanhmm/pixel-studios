# Online models: server

## Classes

- `OnlineModelsAddOn`: the add-on's entry: its routes, and what the studio asks of any model (`AddOns.ModelHost`).
- `OnlineModels`: what can be connected, what is, connecting, changing, removing, and speaking.
- `OnlineFiles`: the add-on's files; the keys' one is readable only by the owner.
- `GeminiSpeech`: asks Google Gemini's voices, and says its refusals in plain words.
- `OwnModels` (2027-01-01): an online model the owner adds himself: its checked fields, adding, changing (a new address needs the key again) and Test.
- `OwnAsk`: asks one by its request format; `studio` sends the studio's own request, and says refusals in plain words.
- `OpenAiLike`: the "works like OpenAI" requests for voices, word timing, pictures, embeddings and chat (a judge).
- `OwnTest`: the small request of each role that Test sends.
- `Judge`: a chat model as a scorer: the question, and the file to judge when it is small and in the studio's data.
- `Multipart`: a multipart form body.
- `Asked`, `Asker`, `Askers` (2027-01-01): one request to a company's model (its definition, saved fields, model, key, role and the studio's request), the asking, and which class asks each (`asks`).
- `GoogleAsk`, `CloudflareAsk`, `FalAsk`, `SarvamAsk`, `ElevenLabsAsk`, `GroqAsk`, `VoyageAsk`, `PhotoroomAsk`, `SightengineAsk`, `VizardAsk`, `OpusClipAsk`, `ShotstackAsk`, `CreatomateAsk`: each company's own API, answered in the studio's shapes; refusals in plain words.
- `Calls`: the shared requests, waiting on a long job (`PIXEL_STUDIOS_POLL_MS`) and downloading what it made (https only, with no key).
- `Make`: the Make tab: the cost first (`rates`), then the request; keeps what came back for a day and saves it to the Library.
- `Made`: the words sent to music and video makers.
- `Answer`: an answer in the shape the studio reads from any model (a WAV, a PNG, JSON, or why not).

## Depends on

The studio's `addons`, `ai`, `config`, `connections`, `http`, `store`, `util`.

## Used by

The studio's add-on loader (named in `addon.json`), and `pixelstudios.ai.Models`.

## Tests

The `online_models` group.
