// Writing a .glb file (2026-12-26: four makers each had their own copy of this). A .glb is a header, the model's JSON, then its numbers.
/** The file from its two parts: json (an object: its buffers entry is set here) and bin (a Uint8Array, padded here). → an ArrayBuffer. */
function p3GlbFile(json, bin) {
  const pad = (n) => (4 - (n % 4)) % 4, binLen = bin.length + pad(bin.length);
  const text = new TextEncoder().encode(JSON.stringify({ ...json, buffers: [{ ...(json.buffers?.[0] || {}), byteLength: binLen }] })), jsLen = text.length + pad(text.length);
  const out = new Uint8Array(28 + jsLen + binLen), dv = new DataView(out.buffer);
  dv.setUint32(0, 0x46546c67, true); dv.setUint32(4, 2, true); dv.setUint32(8, out.length, true);
  dv.setUint32(12, jsLen, true); dv.setUint32(16, 0x4e4f534a, true); out.fill(0x20, 20, 20 + jsLen); out.set(text, 20);
  dv.setUint32(20 + jsLen, binLen, true); dv.setUint32(24 + jsLen, 0x004e4942, true); out.set(bin, 28 + jsLen);
  return out.buffer;
}
