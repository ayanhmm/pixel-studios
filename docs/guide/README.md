# The user's guide

How to use Pixel Studios, one file per part. Start with the studio's front page, [../../README.md](../../README.md).

- [Basics](01-basics.md): start it, the left column, where your data lives, Recently deleted, backups.
- [Connections](02-connections.md): video, clipping and caption sites, your files, config files.
- [Projects](03-projects.md): one site, one shape, one look; clipping projects.
- [Making a video](04-making-a-video.md): scenes, voice and style, crop and watermarks.
- [Catalog: templates](05a-catalog-templates.md): how scenes look and move; tags.
- [Catalog: images](05b-catalog-images.md): pictures, SVG and code images.
- [Catalog: videos, 3D and characters](05c-catalog-videos-3d-characters.md): moving backgrounds, 3D objects, rigged SVG characters.
- [Catalog: movements and downloads](05d-catalog-movements-downloads.md): things that move; where downloads go.
- [The drawing desk](05e-drawing-desk.md): draw characters, places and things that move; tools, layers, a first character.
- [AI Scripts and Auto-pilot](06-ai-scripts-and-auto-pilot.md): scripts from AI agents; chatting with a model that makes things.
- [Project defaults, editing and sound](07-video-settings.md): defaults, editing, scheduling, thumbnails, scene voices, music.
- [Local models](08-local-models.md): tools and models on your own Mac; the locally hosted models add-on, whose own guide takes this chapter's place while it's installed.
- [Openverse, captions and hashtags](09-openverse-captions-hashtags.md).
- [Your instructions and the Idea Board](10-instructions-and-ideas.md): rules for AI agents, creation styles, ideas.
- [Publishing](11-publishing.md): Dashboards, connecting Instagram and YouTube.
- [Open APIs](12-open-apis.md): the free services the studio uses.
- [Problems](13-problems.md): how it was tested, why it can't use the sites' free APIs, when something fails.
- [Add-ons](14-add-ons.md): what they are and how to make one.

## How the app uses these files

Under **⚙ ▾ → How to use** the studio shows one guide: the opening lines of `README.md` (before its first `## `), then every `*.md` file here except this one, in the order of their names, each without its `# ` title line. Joined that way, they are word for word the guide `README.md` used to be (until 2026-12-11), and the app's pages that show one `## ` part of it (Idea Board, Clipping projects, AI Scripts, Connections, Local models, Templates) find it by that heading. So:

- Keep the number at the start of a file's name: it sets the order.
- Start each file with one `# ` title line and an empty line; the parts go under `## ` headings.
- Renaming a `## ` heading that `static/js/pages/guides.js` names (`DOC_PAGES`) breaks that page: change both.
- Pictures are written `../../static/graphics/guide/<file>` (so GitHub shows them); the app serves them at `/graphics/guide/<file>`.
- A link to a part in another file is written `06-ai-scripts-and-auto-pilot.md#heading-in-lower-case-with-dashes` (GitHub's address for it); the app drops the file name and goes to that heading on the same page.
- A link to a file outside this folder (`../../LICENSE`) works on GitHub only: don't use one in a part the app shows.
- A chapter that is an add-on's (2026-12-13: `08-local-models.md`, the locally hosted models add-on's) is read from that add-on's `guide/` folder, the same file name, while the add-on is installed. The short file here is what shows without it.
