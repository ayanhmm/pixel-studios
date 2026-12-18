# manim clips

A short maths clip made by Manim Community Edition (MIT) on this Mac, kept in Catalog → Videos and played in a box in
the scene. Manim runs in the owner's own venv (`user-data/explainer-blocks/manim/.venv`, set up by the guide's steps;
BasicTeX for equations). `host/` holds the recipes, `server/` runs them, `page/` is the block and its Make the clip form.

(2026-12-18) Manim's first start builds its caches, so the status check waits up to 3 minutes and says so when it runs out; Python's own error is shown when Manim is missing. The Catalog card plays the newest clip tagged manim (`sampleNow`), and the form's preview follows a clip just made.
