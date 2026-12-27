# page

- `video-styles.js`: the studio's hooks (`ADDONS["video-styles"]`): `sceneSettings` (the style picked for this scene,
  its settings and seed), `sceneFrames` and `sceneLook`, and `editorPane`, `forDraft`, `styleName`, `styles`, `count`
  for the page.
- `style-settings.js`: the box of the template editor's Video style tab (the last entry of its Blocks side menu): the
  style menu and the picked style's controls under it, each with hover help; only settings that differ from the
  style's own are saved. The preview beside it plays with them.
- `catalog-tab.js`: Catalog → Templates → Video styles (cards, search, try, Creation style card).
- `video-styles.css`: the style menu's width, and a slider with its value beside it.
