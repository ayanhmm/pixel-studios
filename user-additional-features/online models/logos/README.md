# Logos

The logo of the company behind each online model: 128 px PNGs (2027-01-01). A model names one in its `online-model.json` (`"logo": "google"`: this folder's `google.png`, else the studio's `static/graphics/company-logos/google.png`); without one its card shows the line icon of what it does.

## Where each came from

- `google.png`: already here before 2027-01-01 (used by every Gemini model). (2027-01-02) It was the same file as the studio's, so it is kept once, in `static/graphics/company-logos/google.png`: `"logo": "google"` still finds it (the one shared lookup, `connections.Logos`: this folder first, then the studio's company-logos/ and site-logos/).

The other companies have no logo yet (2027-01-01): this computer couldn't download from their sites, so their cards keep the line icon of what they do. To add one, download the 128 px PNG from the company's own site or press page, save it here, and set `"logo"` in its `online-model.json`.
