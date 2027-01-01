# Online models (add-on)

Models that run at a company's own computers and answer with the owner's key (2027-01-01, the owner: "add a different sound connection provider and ask user to enter a different key"). Today: **Google Gemini voices**, 21 more companies' models (2027-01-01, listed below), and **any other online model** the owner adds himself with its web address, key, model name and request format (2027-01-01). Connected in **Connections → Audio → Generation → ＋ Create → Agents → Online models**, tried in the same pop-up, then picked on a voice card like a voice on this computer.

```
addon.json                       id "online-models"
server/                          the routes, the saved ones and their keys, and asking Google (its README)
page/online-models.js, .css      the rows on the Agents tab, the connect pop-up, and the card
page/own-online.js               "Any other online model": its form, Test before Add, and its card
logos/                           each company's logo, a 128 px PNG named by "logo" (its README lists where each came from)
resources/configs/addresses.json where Google's voices are asked
resources/configs/request-formats.json  the request formats an own model can use, and the names of what it can do
user-accessible-models/<name>/   one folder for each model that can be connected: online-model.json
user-data/online-models/         entries.json: the owner's, never in git
(the keys: the studio's user-data/keys/keys.json, as online-models/<model>)
```

## The models (2027-01-01)

One folder each in `user-accessible-models/`; everything its card shows is in its `online-model.json`.

| Kind | Models | Asked by |
|---|---|---|
| Video generation | Gemini Omni 1.2 Flash; MiniMax H3 Max on fal.ai (H3 Max Turbo, the cheaper, in its Model menu; 768p unless another is picked) | `GoogleAsk`, `FalAsk` |
| Video clipping | Vizard, OpusClip | `VizardAsk`, `OpusClipAsk` |
| Video renderers | Shotstack, Creatomate (their own JSON) | `ShotstackAsk`, `CreatomateAsk` |
| Video background removal | Bria and VEED on fal.ai (the same fal.ai key as MiniMax) | `FalAsk` |
| Scoring | Gemini 3.8 Flash as a judge (video, pictures, sound); Sightengine (pictures) | `GoogleAsk`, `SightengineAsk` |
| Image generation | Cloudflare Workers AI (FLUX), Nano Banana 3 | `CloudflareAsk`, `GoogleAsk` |
| Image background removal | Photoroom | `PhotoroomAsk` |
| Voices | Sarvam Bulbul v3, ElevenLabs (the voices of his account) | `SarvamAsk`, `ElevenLabsAsk` |
| Music | Lyria 4, ElevenLabs Music | `GoogleAsk`, `ElevenLabsAsk` |
| Captions | Gemini Transcribe 1, Groq Whisper (both give each word's time) | `GoogleAsk`, `GroqAsk` |
| Semantic index | Gemini Embedding 2, Voyage multimodal 3.5 | `GoogleAsk`, `VoyageAsk` |

What a definition can hold besides the usual: `asks` (which class asks it, `Askers`), `key_id` (a key shared by several: every Gemini one uses `gemini`, fal.ai's `fal`, ElevenLabs' `elevenlabs`), `fields` (a value asked beside the key, checked by its pattern: Cloudflare's account id, Sightengine's API user), `media` (what it works on), `facts` (price, free limit, commercial use and data use, with the day they were read and links), and `rates` (what a made thing costs, shown before it is made).

**Made from the card:** video generation, clipping, renderers, music and video background removal make something you keep, so they aren't tested while connecting and aren't picked by the studio on its own: their card has a **Make** tab (what it will cost, **Make it**, then **Watch** or **Listen** and **Save to Library**). What comes back waits a day in the add-on's `made/` folder.

## Rules

- **The key is its own**, not Auto-pilot's. It is kept in the studio's one file of keys, `user-data/keys/keys.json` (`KeysFile`, as `online-models/<model>`), readable only by the owner, sent only to that company, and never to the page, a log or an error.
- **Never picked by itself.** The studio's "first voice model" is always one on this computer (`Models.first`); an online one speaks only where it was picked, since it sends the words away.
- **His own:** saved as `own-<hex>` in entries.json, its key as `online-models/own-<hex>`. The key is sent only to the address typed with it (redirects are never followed), and changing the address needs the key again. An https address, or http on this computer only. **Test** must work, with exactly what is typed, before **Add**.
- **No counting.** When the company's limit is reached, its refusal is shown and that voice isn't made (the owner: "skip Count requests and stop at the free limit").
- It never uses another add-on. The Agents tab is the locally hosted models add-on's; both share through the studio's `static/js/connections/online-models.js`.

## How to

- **Before you connect** shows the definition's `facts`, as read on the company's own pages that day. Unread terms say so.
- **Add another company's model:** a folder in `user-accessible-models/` with an `online-model.json` (copy one of the same kind), its address in `addresses.json`, and, for a company asked in a new way, a class `<Company>Ask` named in `Askers` and by `asks`.
- **Remove it:** stop the studio, take this folder out, start it. The heading stays and says to ask the administrator; a voice card that names one can't speak until another is picked.
- **Put it back:** the folder into the same place, then `./run.sh`.

## Tests

The `online_models` group (`src/test/java/pixelstudios/web/connections/OnlineModelsTests.java`, with `OwnOnlineModelsTests` and `CompanyModelsTests`) against stand-ins for every company (`FakeOnline`, `FakeCompanies`). No real key is ever used in a test.
