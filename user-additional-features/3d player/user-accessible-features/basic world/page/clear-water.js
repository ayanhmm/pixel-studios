// Basic world: clear water and light patterns under it (2026-12-28, owner: "clear water that bends what's behind it, as a separate choice because the
// scene is drawn twice", "light patterns under water, a cheap moving pattern below water level", "don't build ... true caustics"). Both are a land's
// own choices and start off; off, the water and the ground are drawn exactly as before. Clear water draws the land once more without the water, just
// before the water itself, and the water shows that picture through it, a little bent by its waves and ripples. Light under water is a pattern of bright
// lines that drifts with the video's time over the ground below the water's level, fading with depth: an imitation, not light worked out through the
// waves. Everything follows from the video's time alone. Names start with wb.

const WB_WATER_LOOKS = { plain: "As it is", clear: "Clear (slower to render)" };
const WB_UNDERWATER = { none: "None", soft: "Soft light patterns", bright: "Bright light patterns" };
const WB_UNDER_LIGHT = { soft: 0.4, bright: 0.9 };

/** Clear water: the land drawn without the water (a picture the size of the one being drawn) shows through it. Answers the picture to let go of, or null. */
function wbClearWater(THREE, water, clock) {
  if (!water?.material?.isMeshPhongMaterial || !water.material.transparent) return null;   // (lava and ice stay as they are)
  const behind = new THREE.WebGLRenderTarget(2, 2, { type: THREE.HalfFloatType }), size = new THREE.Vector2(), U = { ...clock.U, wbBehind: { value: behind.texture }, wbBehindSize: { value: new THREE.Vector2(2, 2) } };
  let busy = false;
  water.onBeforeRender = (renderer, scene, camera) => {
    if (busy) return; busy = true;
    const was = renderer.getRenderTarget(); if (was) size.set(was.width, was.height); else renderer.getDrawingBufferSize(size);
    if (behind.width !== size.x || behind.height !== size.y) behind.setSize(size.x, size.y);
    water.visible = false; renderer.setRenderTarget(behind); renderer.render(scene, camera); renderer.setRenderTarget(was); water.visible = true;
    U.wbBehindSize.value.copy(size); busy = false;
  };
  const m = water.material, before = m.onBeforeCompile;
  m.onBeforeCompile = (sh, r) => { before?.call(m, sh, r); Object.assign(sh.uniforms, U);
    sh.vertexShader = "varying vec2 vWbSea;\n" + sh.vertexShader.replace("#include <project_vertex>", "#include <project_vertex>\nvWbSea = (modelMatrix * vec4(transformed, 1.)).xz;");
    sh.fragmentShader = `uniform sampler2D wbBehind; uniform vec2 wbBehindSize; uniform float wdTime; varying vec2 vWbSea;${WD_NOISE_GLSL}\n` + sh.fragmentShader.replace("#include <opaque_fragment>", `#include <opaque_fragment>
      { vec2 ripple = (vec2(wdNoiseG(vWbSea * .9 + wdTime * vec2(.21, .13), 5), wdNoiseG(vWbSea * .9 - wdTime * vec2(.17, .23), 9)) - .5) * .02 + normal.xy * .05;
        vec3 seen = texture2D(wbBehind, gl_FragCoord.xy / wbBehindSize + ripple).rgb; float edge = pow(1. - abs(dot(normal, normalize(vViewPosition))), 3.);
        gl_FragColor = vec4(mix(seen * mix(vec3(1.), diffuseColor.rgb * 1.6, .45), gl_FragColor.rgb, .25 + .6 * edge), 1.); }`); };
  wdKeyOn(m, "wb-clear-water"); m.needsUpdate = true;
  return behind;
}

/** Light under water: a drifting pattern of bright lines on the ground below the water's level (sea: its height), strongest just under the top. */
function wbLightUnderWater(THREE, ground, kind, sea, clock) {
  const by = WB_UNDER_LIGHT[kind]; if (!by || !ground?.material) return ground;
  const U = { ...clock.U, wbUnder: { value: by }, wbSea: { value: sea } }, m = ground.material, before = m.onBeforeCompile;
  m.onBeforeCompile = (sh, r) => { before?.call(m, sh, r); Object.assign(sh.uniforms, U);
    sh.vertexShader = "varying vec3 vWbLand;\n" + sh.vertexShader.replace("#include <project_vertex>", "#include <project_vertex>\nvWbLand = (modelMatrix * vec4(transformed, 1.)).xyz;");
    sh.fragmentShader = `uniform float wdTime, wbUnder, wbSea; varying vec3 vWbLand;${WD_NOISE_GLSL}\n` + sh.fragmentShader.replace("#include <emissivemap_fragment>", `#include <emissivemap_fragment>
      { float deep = wbSea - vWbLand.y; if (deep > 0.) { vec2 q = vWbLand.xz * .55; float a = wdNoiseG(q + wdTime * vec2(.23, .11), 3), b = wdNoiseG(q * 1.31 + vec2(5.2, 1.3) - wdTime * vec2(.13, .27), 7);
        float line = 1. - min(abs(a - b) * 7., 1.); totalEmissiveRadiance += diffuseColor.rgb * vec3(.9, 1., 1.) * line * line * line * wbUnder * smoothstep(0., .35, deep) * exp(-deep * .3); } }`); };
  wdKeyOn(m, "wb-under-light-" + kind); m.needsUpdate = true;
  return ground;
}
