# Auto-pilot's words

`words.json` (2027-01-02): the words of the tools that belong to the add-on itself (load_tools, finish_step, next_line), and the texts used across its folders:

- `parts`: longer texts, as one text or a list of lines. `instructions` is what every chat starts with; `pictures_on_it` is the pictures-on-a-3D-thing description the 3D tools share. Each functionality folder's own long texts sit in its own file (the builder's help in 3d characters, the MCP server's instructions in mcp server, the workflow and test rules in workflows and testing the studio).
- `groups`: the Permissions tab's groups, by id: their name and what each lets Auto-pilot do. Whether a group is allowed, asks first or is never allowed is in the code (`server/api/ToolGroup.java`), not here.
- `tools`: the words of the add-on's own tools, as in each functionality folder's file (see its `resources/README.md`).

A text names a part as `{{name}}`. `{{pictures_on}}` is written in the code (`PicturesOn`), because a tool's answer uses it too.

Nothing here can add a tool, change a type or allow anything: the code holds the tools and every permission, and finds their words by id (`server/dao/AutopilotWords.java`). A tool whose words are missing isn't offered, and the log says which. The unit test `AutopilotWordsTest` checks that every tool has its words and every entry is a tool's. Restart Pixel Studios after a change.
