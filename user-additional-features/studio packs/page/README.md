# Studio packs: page

- `studio-packs.js`: the Studio packs page (`/addon/studio-packs`, in the Workshop menu): packs as cards, a pack opened with tick boxes and Import (calls the studio's own card routes), and the Create pack tab (the other is Showcase).
- `pack-kinds.js`: what a pack can hold, and how each kind is written into a pack and made again.
- `pack-import.js`: brings cards of a pack in (`spkImport`): the page's Import button and Auto-pilot's `import_studio_pack` both use it.
- `pack-workflows.js`: the same for Auto-pilot workflows (they are Auto-pilot's, asked for through its route).
- `studio-packs.css`: its few styles.
