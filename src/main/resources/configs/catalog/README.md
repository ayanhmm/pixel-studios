# configs/catalog/

The studio's built-in Catalog cards, one folder per kind and one file per card (`<id>.json`), or a set (`{"cards": [...]}`).
An add-on's cards go in its own `resources/configs/catalog/<kind>/` and go away with it. Read once at start through ConfigSource
(`config/CardFiles.java`); a wrong card is named in the log and left out. Built-in cards can be copied, not changed.

Every card has `id` (its file's name, never changed), `order` (smaller first; not sent on), `name`, `description` and `tags`.

| Folder | Catalog page | Its own fields |
|---|---|---|
| `movements/` | Templates → Movements | `action` |
| `poses/` | Templates → Poses | `type`, `joints` |
| `aspects/` | Templates → Movable aspects | `pivot` |
| `deliveries/` | Audio → Dialogue delivery | `speed`, `pitch`, `volume`, `reverb`, `pause` |
| `sound-cues/` | Audio → Sound cues | `volume` (1 to 100 %), `en` and `hi` (words said), `match` (words in a Library sound's name, other names or tags) |

The person's own cards are in user-data/catalog/<kind>/, with versions and Recently deleted.
