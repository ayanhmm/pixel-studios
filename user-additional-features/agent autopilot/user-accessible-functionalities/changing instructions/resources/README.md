# Auto-pilot: changing instructions, styles and guides: resources

- `configs/autopilot/words.json` (2027-01-02): what Auto-pilot is told about this folder's tools: each tool's description, the line the chat shows while a tool runs (`progress`), and what each of its settings is (`parameters`; `pieces.shape` is a setting of each piece in a list). It holds text only.

The tools, their settings and types, and who may use them (the Permissions tab's groups) stay in `server/`, which finds each tool's words by its id. A text can never add a tool or allow anything. A tool whose words are missing isn't offered, and the log names the tool and the file. `{{name}}` in a text puts in a longer text of that name (the add-on's own `resources/configs/autopilot/words.json` has them, under `parts`).

Read once at start, with the studio's config files. Restart Pixel Studios after a change. A copy in `user-data/configs/addons/<this folder>/autopilot/words.json` is read in its place.
