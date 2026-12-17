# Step 1 of 4: Setup

Build a video step by step instead of writing one whole document. Each step reads only its own rules. Ask the next step with `GET /api/docs/agents/steps/<stage>?video=<rid>`: its answer carries this step's rules, what the video has so far (cards, voices, scenes, warnings) and a few lines of its story. The whole-document way (`POST /api/reels/<rid>/import` with every scene) still works and is still the fastest for a short video you can write in one go.

## What this step makes

1. **The project.** Pick the project the owner named, or make one only when asked (`POST /api/projects`, see [api.md](../api.md)). Read its own instructions and its **creation style** picks (`GET /api/projects/<pid>`, `project_instructions`) and follow them in every later step. They win over this guide.
2. **The video.** `POST /api/reels {project_id, title, prompts: []}` makes an empty video (Auto-pilot: `create_video` with no scenes): note its id (`r-…`). Every later step names it with `?video=`.
3. **The voice.** The project's voice cards are its voices (`voices[]`: name, model `lm-…`, speed). Use them; don't invent a model name. Set the video's voice style only when the owner's instructions say so (`setup.voice_style`: `plain` or `expressive`).
4. **The cast and places: cards.** Every character, place and thing a scene shows is a card of the video (or of the project, shared by all its videos):
   - Reuse first. Search the Catalog by name and tags (`GET /api/search?q=…&source=images`, or Auto-pilot's `search_catalog` / `search_studio` with `video_id`). A result that is not a card yet says the exact call that adds it.
   - From a Catalog picture, in one call: `POST /api/reels/<rid>/images {from_image: <image id>, variant?}` (Auto-pilot: `set_video_card {video_id, image_id}`). Name, kind and notes are filled from the picture.
   - Nothing fits: a card with Generate settings `{kind, name, notes, gen: {prompt, via}}` (`via` from `/state` → `generators`).
   - Never a card with no picture and no Generate settings: it shows as an empty box.
5. **Cover title** (optional now): a hook of at most 6 words, used in the last step.

## Done when

The video exists, its voice is known, and every character and place the story needs is a card with a picture or Generate settings. Then ask `steps/audio`.
