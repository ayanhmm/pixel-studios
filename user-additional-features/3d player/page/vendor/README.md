# three.js 0.170.0 (MIT: see LICENSE)

Taken on 2026-12-03 from the npm registry (`three-0.170.0.tgz`): `build/three.module.js`, `examples/jsm/loaders/GLTFLoader.js`
and `examples/jsm/utils/BufferGeometryUtils.js`. The only edit: in GLTFLoader.js the import of the utils is
`'./BufferGeometryUtils.js'` (was `'../utils/BufferGeometryUtils.js'`). `ps3d.js` runs them from blob: addresses and points
their `from 'three'` imports at each other, so no import map and no network are needed.
