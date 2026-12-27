# Stick Figure Story

Draws each character as a stick figure of our own, in one of a set of poses (standing, waving, pointing, cheering,
thinking; with Swing arms and legs, a short walk of four poses), over the character's own box, so it stands and moves
where the character does. The character's picture is only hidden while the style is on. The background fades towards
paper and things turn to pencil lines. Works on any scene.

- `addon.json`: id `stick-figure-story`, its settings and Creation style card.
- `page/stick-figure-story.js`: the poses (lines in a 100 × 200 box, the box a character stands in) and the look.
- Mouths aren't drawn: a stick figure has no face, so lip sync doesn't show while this style is on.
