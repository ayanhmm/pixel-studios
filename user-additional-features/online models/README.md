# Online models (add-on)

Models that run at a company's own computers and answer with the owner's key (2027-01-01, the owner: "add a different sound connection provider and ask user to enter a different key"). Today: **Google Gemini voices**. Connected in **Connections → Audio → Generation → ＋ Create → Agents → Online models**, tried in the same pop-up, then picked on a voice card like a voice on this computer.

```
addon.json                       id "online-models"
server/                          the routes, the saved ones and their keys, and asking Google (its README)
page/online-models.js, .css      the rows on the Agents tab, the connect pop-up, and the card
resources/configs/addresses.json where Google's voices are asked
user-accessible-models/<name>/   one folder for each model that can be connected: online-model.json
user-data/online-models/         entries.json and keys.json: the owner's, never in git
```

## Rules

- **The key is its own**, not Auto-pilot's. It is kept in `keys.json`, readable only by the owner, sent only to that company, and never to the page, a log or an error.
- **Never picked by itself.** The studio's "first voice model" is always one on this computer (`Models.first`); an online one speaks only where it was picked, since it sends the words away.
- **No counting.** When the company's limit is reached, its refusal is shown and that voice isn't made (the owner: "skip Count requests and stop at the free limit").
- It never uses another add-on. The Agents tab is the locally hosted models add-on's; both share through the studio's `static/js/connections/online-models.js`.

## How to

- **Add another company's model:** a folder in `user-accessible-models/` with an `online-model.json` (copy gemini-voices), its address in `addresses.json`, and, when it is asked in another way, a class beside `GeminiSpeech` named by `speaks`.
- **Remove it:** stop the studio, take this folder out, start it. The heading stays and says to ask the administrator; a voice card that names one can't speak until another is picked.
- **Put it back:** the folder into the same place, then `./run.sh`.

## Tests

The `online_models` group (`src/test/java/pixelstudios/web/connections/OnlineModelsTests.java`) against a stand-in for Google. No real key is ever used in a test.
