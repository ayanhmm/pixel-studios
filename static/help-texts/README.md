# static/help-texts/

The words of every "?" button in the main studio. One JSON file per area of the site; the file's name is the area, and
every id in it starts with that area and a dot (`clips-editor.timeline`). The studio sends all of them to the page in one
script (`/help-texts.js`, made by `HelpTextFiles.java`) before the first draw, so no "?" waits for a request.

Add-ons keep their own texts in their own folder, named in their `addon.json` under `"help_texts"`; the area of those ids
is the add-on's id. Core never holds an add-on's texts.

How to write one, and the fields an entry can have: docs/creation-context/how-to-write-a-question-mark.md.
To read every text on one page: `src/main/tools/help-proof/help-proof.sh` (Windows: `help-proof.bat`).

| File | Area |
|---|---|
| `catalog.json` | Catalog: Templates, Audio, a page of blocks, Rigging (movements, poses, movable aspects), and the card button beside a choice of Catalog cards |
| `clips-editor.json` | The Clips editor: the timeline and a scene's tabs (Scene, Camera, Images, BG, Clip voice, Delivery settings), and the layers they open in the template editor |
| `connections.json` | Connections: each section (video, audio, image, scoring, semantic index, background removal), Open APIs, and adding or editing a website |
| `library.json` | Library: adding from online libraries or files, Filters (Hide faulty, Accuracy), and Catalog → Audio's Dialogue delivery and Voice samples |
| `pages.json` | Whole pages and their parts: Idea Board, Compiling, All generations, Prompts, New project's task and site, a picture's or sound's edit window, Semantic search in Filters |
| `project.json` | A project page: Default settings (sound, captions, voice, style), the voices of a project or video, BG Elements, Prompts and Creation style |
| `settings.json` | Site Settings (Appearance, Page menus, Developer tools) and the Settings menu's Recently deleted |
| `template-editor.json` | The template editor: Backdrop, Camera, Text, Audio, Smart overlays and Staging (layers, visibility) |
| `top-bar.json` | The top bar's "?" on Home, Workshop, Projects, Dashboards, a project, a video and a template, and the "?" any page has |
| `video-setup.json` | The video editor: Setup (voice, equaliser, ducking, checks), Branding (crops, captions, thumbnail), Components → Audio and the Video music card |
