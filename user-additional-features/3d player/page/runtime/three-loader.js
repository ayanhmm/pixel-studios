// The 3D player's runtime (2026-12-03). A plain script with no link to the studio's page (static/js/): the studio's page
// loads it for previews, and the studio's renderer gets a copy inside each scene that has a 3D character
// (server/service/SceneEmbedderImpl.java puts it there). It plays a .glb as a see-through canvas on top of the picture's poster:
//
//   * every frame is a pure function of the time t (seek(t)): the same t gives the same picture, so renders are repeatable;
//   * three.js (MIT, vendor/) is read from text and run from blob: addresses, so the same code works from the studio's
//     server, from a scene's own HTML, and without a network;
//   * a model's own animation clips play; known skeletons (MakeHuman, Mixamo, Ready Player Me, VRM, plain names) are mapped
//     to the studio's jointed part names (head, arm-l, forearm-r, leg-l, shin-r…), so a movement card's steps
//     {part, kind, amount, speed, keys…} move the 3D character the way they move a drawn one (keys may also carry
//     swing (forward/back) and twist (about the bone's own length), which a flat drawing has no use for);
//   * face shapes (morph targets: mouth open, blink, smile…) give talking, blinking and expressions.
(function () {
  "use strict";
  const PS3D = (window.PS3D = window.PS3D || {});
  PS3D.version = 1;

  // ---- three.js from text (no import map, no network) -------------------------------------------------------------
  let LIB = null;
  PS3D.lib = (srcs) => LIB || (LIB = (async () => {
    const blob = (s) => URL.createObjectURL(new Blob([s], { type: "text/javascript" }));
    const three = blob(srcs.three);
    const bgu = blob(srcs.bgu.replace(/from 'three'/g, `from '${three}'`));
    const gltf = blob(srcs.gltf.replace(/from 'three'/g, `from '${three}'`).replace("'./BufferGeometryUtils.js'", `'${bgu}'`));
    const THREE = await import(three);
    const { GLTFLoader } = await import(gltf);
    return { THREE, GLTFLoader };
  })());
  /** The three sources fetched from the studio's server (the studio's page). */
  PS3D.fetchSrcs = async (base = "/addons/3d-player/page/vendor/") => {
    const get = (n) => fetch(base + n).then((r) => { if (!r.ok) throw new Error(n + " " + r.status); return r.text(); });
    const [three, gltf, bgu] = await Promise.all([get("three.module.js"), get("GLTFLoader.js"), get("BufferGeometryUtils.js")]);
    return { three, gltf, bgu };
  };
})();
