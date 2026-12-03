# Open APIs

Free online libraries (no account or key). Everything of theirs is in this folder; the studio has only the slot they plug
into (`AddOns.OpenApi`, the **Online libraries** tab).

```
open apis/                      what every API needs: the search box (page/)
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
```

**Take out any API folder, or any one functionality, and restart the studio:** its card under ＋ Add → Online libraries,
its Generate choice and its Connections card are gone, and its routes answer 404. A folder inside another goes with it.
Keep each outer folder's own files while anything inside it stays. Files already saved stay and keep working (saved
animations play; licences and credits are shown: that is the studio's own, for any saved file).

**Folders load only from their proper places:** directly in `user-additional-features/`, or directly in the
`user-accessible-…` folder that the add-on above names in its `addon.json` (`holds`). A folder put anywhere else is
ignored (it isn't built either).

Each folder has `addon.json`, and as needed `server/` (Java), `page/` (scripts and styles), `settings.txt` (addresses and
the Connections card; a line of the same name in the studio's `settings.txt` wins) and `logos/<connection id>.png`.
