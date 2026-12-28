// 3D scenes: the camera's lens (2026-12-26): a soft background, a colour look, a tilted or hand-held camera, one that circles, and the ways one shot gives way to the next. A shot that uses none of it is
// drawn exactly as before. No link to the page: it also runs inside a scene being rendered. Names start with st3.
const ST3_BLUR = { soft: 1, strong: 2.2 }, ST3_RAY = { soft: 0.55, strong: 1.25 }, ST3_SHADE = { soft: 0.55, strong: 1 }, ST3_HAND = { light: 0.45, strong: 1.2 }, ST3_FADE = 0.6;   // seconds from one shot to the next
const ST3_GRADES = {   // [how much colour is left, contrast, brightness, a tint, how dark the corners are, a glow]
  warm: [1.08, 1.03, 1.02, [1.08, 1, 0.86], 0.12, 0], cold: [0.8, 1.04, 0.98, [0.86, 0.98, 1.14], 0.16, 0], bright: [1.32, 1.06, 1.04, [1, 1, 1], 0, 0],
  grey: [0, 1.12, 1, [1, 1, 1], 0.22, 0], old: [0.12, 1.02, 0.98, [1.14, 0.98, 0.74], 0.42, 0], dream: [1.05, 0.94, 1.06, [1.05, 0.98, 1.06], 0, 0.55], dark: [0.62, 1.14, 0.74, [0.86, 0.95, 1.1], 0.5, 0],
};
/** What a shot's own way of filming does to a camera at a moment. even: how far through the shot (0..1). */
function st3Handled(cam, shot, t, even) {
  let { pos, look } = cam; const out = pos.map((v, i) => v - look[i]);
  if (shot.round) { const a = shot.round * Math.PI / 180 * even, c = Math.cos(a), s = Math.sin(a); pos = [look[0] + out[0] * c + out[2] * s, pos[1], look[2] - out[0] * s + out[2] * c]; }
  const by = ST3_HAND[shot.shake]; let roll = shot.lean || 0;
  if (by) { const k = by * Math.min(1.5, Math.hypot(...out) * 0.1) * 0.16, w = (a, b, c) => Math.sin(t * a + c) * 0.6 + Math.sin(t * b + c * 2.3) * 0.4; look = [look[0] + w(5.1, 11.3, 0) * k, look[1] + w(6.3, 13.7, 1) * k, look[2] + w(4.7, 9.9, 2) * k]; pos = [pos[0] + w(2.9, 5.3, 3) * k, pos[1] + w(3.7, 6.1, 4) * k, pos[2] + w(2.3, 4.9, 5) * k]; roll += w(3.1, 7.7, 6) * by * 0.9; }
  return { ...cam, pos, look, ...(roll ? { roll } : {}) };
}
/** Draws a land through a lens. → {draw(shot, cam), dispose()}: with a blur or a colour look in two steps, else straight. */
function st3Lens(S) {
  const { THREE, renderer } = S; let kit = null; const size = new THREE.Vector2();
  const make = () => {
    const to = new THREE.WebGLRenderTarget(2, 2, { samples: 4, type: THREE.HalfFloatType, depthTexture: new THREE.DepthTexture(2, 2) }), box = new THREE.PlaneGeometry(2, 2), eye = new THREE.OrthographicCamera(-1, 1, 1, -1, 0, 1), scene = new THREE.Scene();
    const m = new THREE.ShaderMaterial({ depthTest: false, depthWrite: false, uniforms: { pic: { value: to.texture }, deep: { value: to.depthTexture }, px: { value: new THREE.Vector2() }, near: { value: 0.1 }, far: { value: 100 }, focus: { value: 5 }, blur: { value: 0 }, grade: { value: new THREE.Vector4() }, tint: { value: new THREE.Vector3(1, 1, 1) }, glow: { value: 0 }, sun: { value: new THREE.Vector2() }, rays: { value: 0 }, shade: { value: 0 }, tanv: { value: new THREE.Vector2(1, 1) } },
      vertexShader: "varying vec2 at; void main() { at = uv; gl_Position = vec4(position.xy, 0., 1.); }",
      fragmentShader: `#include <packing>
        uniform sampler2D pic, deep; uniform vec2 px, sun; uniform float near, far, focus, blur, glow, rays, shade; uniform vec2 tanv; uniform vec4 grade; uniform vec3 tint; varying vec2 at;
        float away(vec2 p) { return -perspectiveDepthToViewZ(texture2D(deep, p).x, near, far); }
        vec3 seen(vec2 p) { float z = away(p); return vec3((p * 2. - 1.) * tanv * z, -z); }   // where a point of the picture is, from the camera
        float corners(vec2 p) {   // live corner shading (2026-12-28): how much of what is around a point stands in front of it, from the depth alone (no light is traced)
          vec3 P = seen(p), N = normalize(cross(dFdx(P), dFdy(P))); float r = .55, R = r / max(-P.z * tanv.y, .05) * .5, o = 0., a0 = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(.06711056, .00583715)))) * 6.2832;   // (a fixed pattern by place on the picture: the same every frame)
          for (int i = 0; i < 12; i++) { float k = (float(i) + .5) / 12., a = a0 + float(i) * 2.39996; vec2 q = p + vec2(cos(a), sin(a) * px.x / px.y) * R * sqrt(k);
            if (texture2D(deep, q).x > .99995) continue; vec3 d = seen(q) - P; float l = length(d); o += max(dot(N, d / max(l, 1e-4)) - .1, 0.) * (1. - smoothstep(r * .5, r * 2., l)); }
          return min(o / 12. * 1.6, 1.); }
        float soft(float z) { return min(max((abs(z - focus) - focus * .12) / max(z, .1), 0.), 1.) * blur; }
        void main() {
          vec3 c = texture2D(pic, at).rgb; float z = away(at), own = soft(z);
          if (blur > 0.) { vec3 sum = c; float n = 1.;
            for (int i = 1; i < 60; i++) { float k = sqrt(float(i) / 60.), a = float(i) * 2.39996; vec2 p = at + vec2(cos(a), sin(a)) * k * blur * px; float q = away(p), s = q > z ? min(soft(q), own) : soft(q), w = smoothstep(k * blur - .12, k * blur + .12, s); sum += texture2D(pic, p).rgb * w; n += w; }
            c = sum / n; }
          if (shade > 0.) c *= 1. - corners(at) * .75 * shade * step(texture2D(deep, at).x, .99995);   // (the sky has no corners)
          if (glow > 0.) { vec3 g = vec3(0.); for (int i = 0; i < 24; i++) { float k = sqrt((float(i) + .5) / 24.), a = float(i) * 2.39996; g += max(texture2D(pic, at + vec2(cos(a), sin(a)) * k * 2.6 * px).rgb - .35, 0.); } c += g / 24. * glow; }
          if (rays > 0.) { vec2 d = (sun - at) / 48., p = at; float a = 0., w = 1.;   // light rays: the bright sky between here and the sun, smeared toward it (nothing in front lets it through)
            for (int i = 0; i < 48; i++) { p += d; vec2 q = min(max(p, 0.), 1.); a += step(.99995, texture2D(deep, q).x) * max(dot(texture2D(pic, q).rgb, vec3(.333)) - .25, 0.) * w; w *= .955; }
            c += vec3(1., .94, .82) * a / 48. * rays; }
          c = pow(max(c, 0.), vec3(1. / 2.2));
          float l = dot(c, vec3(.299, .587, .114)); c = mix(vec3(l), c, grade.x) * tint; c = (c - .5) * grade.y + .5; c *= grade.z; vec2 e = at - .5; c *= 1. - grade.w * smoothstep(.18, .62, dot(e, e) * 1.5);
          gl_FragColor = vec4(pow(min(max(c, 0.), 1.), vec3(2.2)), 1.);
          #include <colorspace_fragment>
        }` });
    const quad = new THREE.Mesh(box, m); quad.frustumCulled = false; scene.add(quad);
    return { to, m, scene, eye, dispose() { to.depthTexture.dispose(); to.dispose(); box.dispose(); m.dispose(); } };
  };
  return {
    draw(shot, cam) {
      const blur = ST3_BLUR[shot?.blur] || 0, look = ST3_GRADES[shot?.look], rays = S.sunAt && ST3_RAY[shot?.rays] ? st3SunOnScreen(S) : null, shade = ST3_SHADE[shot?.shade] || 0; if (!blur && !look && !rays && !shade) return S.draw();
      kit ||= make(); const { to, m, scene, eye } = kit, u = m.uniforms, [colour, contrast, bright, tint, corners, glow] = look || [1, 1, 1, [1, 1, 1], 0, 0]; renderer.getDrawingBufferSize(size); if (to.width !== size.x || to.height !== size.y) to.setSize(size.x, size.y);
      u.px.value.set(0.014 * size.y / size.x, 0.014); if (size.x > size.y) u.px.value.multiplyScalar(1.5); u.near.value = S.camera.near; u.far.value = S.camera.far; u.focus.value = Math.max(0.3, Math.hypot(...cam.pos.map((v, i) => v - cam.look[i]))); u.blur.value = blur; u.grade.value.set(colour, contrast, bright, corners); u.tint.value.set(...tint); u.glow.value = glow; u.rays.value = rays ? ST3_RAY[shot.rays] * rays.k : 0; if (rays) u.sun.value.set(rays.x, rays.y);
      const tan = Math.tan((S.camera.fov * Math.PI) / 360); u.shade.value = shade; u.tanv.value.set(tan * S.camera.aspect, tan);
      renderer.setRenderTarget(to); renderer.render(S.scene, S.camera); renderer.setRenderTarget(null); renderer.render(scene, eye);
    },
    dispose() { kit?.dispose(); kit = null; },
  };
}
/** Where the sun is on the picture ({x, y} 0..1 from the bottom left) and how much of its rays show (k: none when it is behind the camera, fewer far off the picture). */
function st3SunOnScreen(S) {
  S.camera.updateMatrixWorld(); const v = new S.THREE.Vector3(...S.sunAt).project(S.camera); if (v.z > 1 || v.z < -1) return null;   // (where the camera is now, not where it was drawn last)
  const x = v.x * 0.5 + 0.5, y = v.y * 0.5 + 0.5, off = Math.hypot(x - 0.5, y - 0.5);
  return { x, y, k: Math.max(0, Math.min(1, 1 - (off - 0.6) / 0.9)) };
}
/** What lies over a shot at a moment because of how it began, or how the next one will: {old (the shot before, still to be seen), k (0..1 how much of it), cover ("#000" or "#fff"), dark (0..1)}, or null. */
function st3Between(shots, i, t) {
  const s = shots[i], next = shots[i + 1], half = ST3_FADE / 2, dip = (x) => ({ black: "#000", white: "#fff" })[x?.cut]; if (!s) return null;
  const len = (x) => Math.min(ST3_FADE, Math.max(0.1, (x.t1 - x.t0) * 0.6));
  if (s.cut === "fade" && i && t < s.t0 + len(s)) return { old: shots[i - 1], k: 1 - st3Smooth((t - s.t0) / len(s)) };
  if (dip(s) && t < s.t0 + half) return { cover: dip(s), dark: 1 - st3Smooth((t - s.t0) / half) };
  if (dip(next) && t > next.t0 - half) return { cover: dip(next), dark: st3Smooth((t - next.t0 + half) / half) };
  return null;
}
