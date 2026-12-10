# 3D player: page

The page part of the 3D player add-on.

- `3d-player.css`: 3D player: the page's own look is the studio's; only what's special to it
- `3d-player.js`: The 3D player's part of the studio's page: import a .glb as a picture (with a poster made from the same view the player draws)
- `look.html`: a bare page that draws a 3D object, for look.js
- `look.js`: draws a 3D object from chosen angles (look.html?model=&views=&variant=)
- `prop-draw.js`: The 3D player's "Draw a prop": add basic shapes one at a time, move, resize, turn and colour them with a live preview, then save it as a 3D thing
- `prop-form.js`: The 3D player's "🧱 Make a prop" form: the one place a prop is made, whichever way it is built
