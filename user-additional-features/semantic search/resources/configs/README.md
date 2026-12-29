# Semantic search: its limits

`semantic-index.json` (2026-12-29): how the index's files are laid out. Numbers and names only; a missing or unreadable
file, or a value that isn't allowed, means these defaults. Keep your own copy in
`user-data/configs/addons/semantic search/semantic-index.json` (it replaces this one). Read when the studio starts.

- `start_files`: how many files a new index starts with (a power of two, 1 to 1024; 16).
- `split_above_kb`: when the average file is bigger than this, the number of files doubles, up to the owner's maximum in
  Site Settings → Semantic index (256).
- `shipped_sources`: the lists the studio ships items of (templates, blocks, movements…). After the studio is updated
  only these are compared again, not every item.
- `shipped_folders`: the folders (inside the studio's own folder) whose files count as "shipped": when a file in them is
  added, removed or changed, the studio was updated. `user-data` folders are never counted.
