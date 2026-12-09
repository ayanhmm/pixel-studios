# 🧱 Sculta prop maker (a part of the 3D player, 2026-12-09) — GPL-3.0, optional

Props made with **Sculta** (`sculta-3d` 0.4.6 by wrong-nebula, <https://github.com/wrong-nebula/sculta>), a small solid-modelling engine run in the page as WebAssembly. Its strength is shapes with real hollows and cut-outs: goblets, cogwheels, arched windows, tridents, vases. It is the **optional** prop maker: the studio's own **Prop maker** (no third-party code) is the default. The 3D player's **🧱 Make a prop** form offers both when both are installed ("Pixel Studios (built-in)" or "Sculta"); the two need not make the same props.

## ⚠️ Licence: read this before this folder goes anywhere

- Sculta is **GPL-3.0-or-later**. Its `LICENSE` is kept unchanged in `sculta/`.
- **If the studio is ever shared, hosted for other people or sold, this folder must either be left out, or the whole thing it is part of must be offered under the GPL with its source.** Leaving the folder out is clean: the studio and the other add-ons work without it.
- It is kept in a folder of its own so the licence stays contained. **Nothing outside this folder imports or reads Sculta's code**: not the studio's core, not the 3D player, not the other add-ons. The 3D player's form only calls the small "prop engine" interface this add-on registers (`ADDONS["3d-player"].propEngines`).
- Take the folder away and its props and button choice go; nothing else changes.

## Files

- `sculta/edge.js` — Sculta's `lib/edge.mjs` byte for byte, under another name so the studio serves it as a script (sha256 `4c73b5e9549e013d5504ea6e3fe70de6c7cf0b5a159bd4196a613e59f2d7ee1f`); `sculta/sculta.wasm` unchanged (sha256 `ecc2059dc9b40a2a5a0be4de0147a12227dbd45405714ecfccac6bb23f4513d3`); `sculta/LICENSE` (GPL-3.0); `sculta/sculta-package.json` (its `package.json`).
- `page/sculta-engine.js` — our page code: reads the recipe, makes the Sculta script from the sliders, asks Sculta for a .glb (`exportMesh(code, "glb", {scene: true, strict: true})`), and registers the engine.
- `recipes/*.json` — one recipe per prop (add a file, no code): `params` (sliders: `number` (with `integer: true` for counts), `choice` with a `map` of option → colour `r,g,b`, `color`) and `script`, a list of Sculta lines with `{slider}` places. Only the recipe's own text and numbers held to their ranges ever reach Sculta: nobody types a script. Sculta's `strict` mode refuses anything not watertight, with a message.
- `server/ScultaPropMakerAddOn.java` — lists the recipes (`GET /api/sculta-prop-maker/recipes`); shares no code with the other add-ons.

## Making a recipe

A recipe's script is Sculta-Pipe (`sculta spec` lists it; the sword, wheel and goblet below are enough to start). Sculta is Z-up in metres (its .glb comes out Y-up). Make the prop stand along z, test the extremes of every slider (a combination that isn't watertight is refused: make such sliders relative to each other, as the goblet's wall thickness is), and look at it before keeping it. Tests fuzz every recipe.

## 3D props with Sculta (the Guide's text, kept here)

Sculta turns a few lines of text into a 3D object. It is **for hard-edged things** (swords, wheels, thrones, pillars, crowns, vessels, windows), **not for organic shapes** (a conch, a fruit, hair, a face, an animal, clothes): those failed or look wrong. The prop is a still 3D thing; the 3D player's whole-model movements (spin, bob, pulse, shake) can still move it.

An agent that wants a prop the recipes don't make, and has Sculta installed on the owner's Mac (`npm`'s `sculta-3d`; never install packages without asking), can write the object as text, one named part per line, and run `node …/sculta.mjs eval --strict --scene --out prop.glb --render prop.png prop.sculta`, look at `prop.png`, and bring `prop.glb` in with **🧊 Add a 3D model**. Example (a sword):

```
blade = extrude2d([(-0.04,0),(0.04,0),(0.04,0.9),(0,1.0),(-0.04,0.9)], -0.01, 0.01) | rot(90,0,0) | mat("steel", color=(0.8,0.82,0.86), metallic=0.9, roughness=0.2)
guard = box(0.32, 0.05, 0.05, at=(0,0,-0.02)) | mat("gold", color=(0.85,0.65,0.2), metallic=0.9, roughness=0.3)
grip = cyl(0.025, 0.22, at=(0,0,-0.16)) | mat("leather", color=(0.35,0.2,0.1), roughness=0.8)
pommel = sphere(0.045) | move(0,0,-0.29) | mat("gold2", color=(0.85,0.65,0.2), metallic=0.9, roughness=0.3)
```

Check: a recognisable hard object, upright, colours that suit the story, a .glb under the studio's 60 MB limit. Nothing from Sculta's folder is copied outside this add-on.

## Tests

Group `sculta_prop_maker`: the add-on is listed, its files are served (not its server code); `tests/sculta_prop_maker_test.mjs` (node, the real wasm) makes every recipe at its defaults, extremes and random settings and checks the .glb, that the script is made only from recipe text and held numbers, that counts are whole numbers, and that a broken script says "Sculta couldn't make that"; a studio built without this folder has no Sculta engine.
