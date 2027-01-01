# Locally hosted models: page

## Files

- `local-models.js`: the Locally hosted section of a Connections page (cards, ＋, the editor, Start, Stop, Test, the log). Loaded after the studio's page; it gives the studio `ADDONS["locally-hosted-models"]`, which the studio's `static/js/connections/local-models.js` hands the section to. Without this add-on that studio file shows the section with the contact-admin message.
- `model-setup.js`: the Agents tab of Connections → ＋ Create (Quick setup, and the row that opens your own model's form): the models that come with the app and aren't in Connections yet, what each would download, and setting one up.
- `local-models.css`: how the cards and editor look.

## Tests

The `page_checks` and `local_models` groups.
