# Open APIs

Every built-in open API: the free online libraries (no account or key; searched in the studio, through the slot
`AddOns.OpenApi`, the **Online libraries** tab), and (2026-12-10) the open APIs that are only listed in Connections, for
scoring, background removal and rendering (cards in config files, no code).

```
open apis/                      what they share: field names (the search box is the studio's, static/js/ui/library-search.js)
  user-accessible-apis/
    wikimedia commons api/      what Commons' parts share: search, licence checks, commonsApi
      user-accessible-api-functionalities/
        pictures/               pictures and SVG drawings
        videos/
    openverse api/              what Openverse's parts share: licences, filters, openverseApi
      user-accessible-api-functionalities/
        pictures/
        sounds/                 music, sound effects, ambience
    lottiefiles api/            lottieApi
      user-accessible-api-functionalities/
        animations/
    ambientcg api/              ambientcgApi, ambientcgSite, ambientcgLicence (2026-12-27)
      user-accessible-api-functionalities/
        materials/              surface materials (CC0) for the 3D player's Surface, saved into Images
    crema-d api/                cremadApi, cremadDataset, cremadSite, cremadLicence (2026-12-31)
      user-accessible-api-functionalities/
        emotion recordings/     actors' recordings by emotion, saved into Audios
    nasa api/                   what NASA's parts share: search, whose an item is, its files' addresses
      user-accessible-api-functionalities/
        pictures/
        videos/                 with how big each is, before saving
    hugging face spaces api/    cards only
      user-accessible-api-functionalities/
        scoring/
        picture background removal/
        video background removal/
    renderer apis/              cards only: Shotstack, Creatomate, JSON2Video, Editframe, Remotion, Rendi, Revideo, Motion Canvas
```

**Take out any API folder, or any one functionality, and restart the studio:** its card under ＋ Add → Online libraries,
its Generate choice and its Connections card are gone, and its routes answer 404. A folder inside another goes with it.
Keep each outer folder's own files while anything inside it stays. Files already saved stay and keep working (saved
animations play; licences and credits are shown: that is the studio's own, for any saved file).

**Folders load only from their proper places:** directly in `user-additional-features/`, or directly in the
`user-accessible-…` folder that the add-on above names in its `addon.json` (`holds`). A folder put anywhere else is
ignored (it isn't built either).

Each folder has `addon.json`, and as needed `server/` (Java), `page/` (scripts and styles), `resources/configs/` (`addresses.json`, the
Connections cards in `sites/`, and (2027-01-02) `lists/sources.json`: the library as a source of Catalog items, its id, name,
source tag and other names, so adding a library changes none of the studio's own files; the studio's config files win for the same name or id) and `logos/<connection id>.png`.
