# 3D player: page

The page part of the 3D player add-on.

- `3d-player.css`: 3D player: the page's own look is the studio's; only what's special to it
- `3d-player.js`: The 3D player's part of the studio's page: import a .glb as a picture (with a poster made from the same view the player draws)
- `look.html`: a bare page that draws a 3D object, for look.js
- `look.js`: draws a 3D object from chosen angles (look.html?model=&views=&variant=)
- `overview.js`: this add-on's page: the models as pictures, one opened in 3D at a time, and importing
- `preview-picture.js`: the Preview picture box and what sets it
- `worlds/`: what the smooth and the blocky world makers share; `world-motion.js` (2026-12-27): one noise for everything that moves, wind (also for many copies of one plant, 2026-12-28), waves, bumpy ground, wobble and rough shapes, worked out from the video's time and a seed only
- `stages/`: 3D scenes: a cast acting on a land, filmed in shots; plays them in previews and in renders
- `pictures-on/`: 2D pictures pressed onto any 3D thing or land, and the list every maker shows for them
- `prop-draw.js`: The 3D player's "Draw a prop": add basic shapes one at a time, move, resize, turn and colour them with a live preview, then save it as a 3D thing
- `prop-form.js`: The 3D player's "🧱 Make a prop" form: the one place a prop is made, whichever way it is built
- `prop-preview.js`: the live 3D preview both prop windows show
- `glb-file.js`: a 3D thing's own file: writes it, keeps how it was made in it, and opens the maker it was made in again (✎ Edit, for a thing or a variant)
- `key-moments.js`: a movement from its key moments (easing, sampling, playing it on a stage), for the 3D and the blocky movement makers
