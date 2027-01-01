# Online models: configs

- `request-formats.json` (2027-01-01): for "Any other online model": `formats` (`openai`, `studio`: name, about, roles) and `roles` (the names the form shows for what it does). What each format sends is code (`OpenAiLike`, `OwnAsk`).
- `addresses.json`: `geminiVoicesApi`, where Google's voices are asked. The page links (keys, limits) are in each model's own `online-model.json`.
