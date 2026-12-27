// 3D runtime: previews in the studio's page, and playing inside a rendered scene.
(function () {
  "use strict";
  const PS3D = window.PS3D;
  const over = (img) => {
    const host = document.createElement("div");
    host.style.cssText = img.style.cssText;
    const placed = img.style.position === "absolute" && img.style.width;   // a thing's picture, placed so its drawing fills its box: the model goes exactly there
    Object.assign(host.style, { position: "absolute", ...(placed ? {} : { left: "0", top: "0", width: "100%", height: "100%" }), pointerEvents: "none", transformOrigin: img.style.transformOrigin || "50% 50%" });
    if (img.closest(".th")) host.style.filter = getComputedStyle(img).filter;
    img.after(host);
    return host;
  };

  // ---- previews in the studio's page: every <img data-ps3d="…glb"> gets a canvas over it ---------------------------------------
  const MOUNTED = new WeakMap();
  /** The model a picture names, live over it and doing what the picture says. */
  const onPicture = async (img) => {
    if (getComputedStyle(img.parentElement).position === "static") img.parentElement.style.position = "relative";
    const o = JSON.parse(img.dataset.ps3dOpts || "{}"), stage = await PS3D.stage(over(img), { buffer: img.dataset.ps3d, room: true, view: o.view });
    stage.set({ ...o, moves: JSON.parse(img.dataset.ps3dMoves || "[]"), said: JSON.parse(img.dataset.ps3dSaid || "[]") });
    return stage;
  };
  /** (2026-12-26) Everything 3D in root as it is t seconds in, as still pictures instead of live ones. One that can't be drawn keeps its flat picture. */
  PS3D.stillAll = async (root, t) => {
    const shot = (box) => box.querySelectorAll("canvas").forEach((cv) => { const im = document.createElement("img"); im.src = cv.toDataURL(); im.setAttribute("style", cv.getAttribute("style") || ""); cv.replaceWith(im); });
    await PS3D.stillLands?.(root, t, shot);   // 3D scenes behind the scene (page/stages/stage-play.js)
    for (const img of root.querySelectorAll("img[data-ps3d]")) {
      if (MOUNTED.has(img)) continue;
      MOUNTED.set(img, {});
      try { const stage = await onPicture(img); stage.seek(t); shot(img.nextElementSibling); stage.dispose(); img.style.visibility = "hidden"; } catch (e) { MOUNTED.delete(img); console.warn("3D player:", e); }
    }
  };
  /** A model already live over its picture, turned (degrees) as it stands: false when there is none. */
  PS3D.turnLive = (img, turn, tilt) => { const stage = MOUNTED.get(img)?.stage; stage?.set({ yaw: Number(turn) || 0, lift: Number(tilt) || 0 }); return !!stage; };
  /** Put a live model over each picture of root that names one (data-ps3d = the .glb's address; data-ps3d-moves, data-ps3d-said = JSON). */
  PS3D.mountAll = async (root = document) => {
    PS3D.mountLands?.(root);   // 3D scenes behind the scene (page/stages/stage-play.js)
    for (const img of root.querySelectorAll("img[data-ps3d]")) {
      if (MOUNTED.has(img)) continue;
      const rec = { t0: performance.now() };
      MOUNTED.set(img, rec);
      try {
        const stage = await onPicture(img);
        rec.stage = stage; img.style.visibility = "hidden";
        const tick = () => { if (!img.isConnected) { stage.dispose(); return; } stage.seek((performance.now() - rec.t0) / 1000); requestAnimationFrame(tick); };
        requestAnimationFrame(tick);
      } catch (e) { MOUNTED.delete(img); console.warn("3D player:", e); }
    }
  };

  // ---- inside a scene that is being rendered: the studio's renderer drives it with hf-seek ------------------------------------
  /** Called from a scene's own script: sources and models are inside the page (base64). */
  PS3D.unpack = async (b64) => {   // a file inside the page: base64 of a gzip (squeezed, to fit the renderer)
    const s = atob(b64), u = new Uint8Array(s.length); for (let i = 0; i < s.length; i++) u[i] = s.charCodeAt(i);
    return new Uint8Array(await new Response(new Blob([u]).stream().pipeThrough(new DecompressionStream("gzip"))).arrayBuffer());
  };
  PS3D.boot = (srcs64, models64) => {
    PS3D.srcs64 = srcs64;
    const open = PS3D.unpack;
    const txt = async (b) => new TextDecoder().decode(await open(b));
    const stages = [];
    const ready = (async () => {
      const srcs = { three: await txt(srcs64.three), gltf: await txt(srcs64.gltf), bgu: await txt(srcs64.bgu) };
      for (const img of document.querySelectorAll("img[data-ps3d]")) {
        const b64 = models64[img.dataset.ps3d];
        if (!b64) continue;
        const host = over(img);
        const o = JSON.parse(img.dataset.ps3dOpts || "{}"), u = await open(b64), stage = await PS3D.stage(host, { buffer: u.buffer, srcs, room: true, view: o.view });
        stage.set({ ...o, moves: JSON.parse(img.dataset.ps3dMoves || "[]"), said: JSON.parse(img.dataset.ps3dSaid || "[]") });
        img.style.visibility = "hidden"; stages.push(stage);
      }
    })();
    (window.__hf = window.__hf || {}).buildReady = window.__hf.buildReady || {};
    window.__hf.buildReady.ps3d = ready;
    let last = 0;
    window.addEventListener("hf-seek", (e) => { last = e.detail.time; for (const s of stages) s.seek(last); });
    ready.then(() => { for (const s of stages) s.seek(last); });
  };
})();
