// Movement maker, part 4: arm poses and the helpers that turn moments into a movement's steps (2026-12-11).
// A pose is {arm turn, swing, twist, forearm turn, swing, twist, hand turn, swing, twist} for the arm on the SCREEN'S RIGHT
// (the character's own left); the other arm mirrors it. They were worked out on a built character, so the elbow, wrist and
// palm land where the pose needs them (the same way as the 3D player's own poses). Names start with p3g.

const P3G_POSE = {
  rest: [0, 0, 0, 0, 0, 0, 0, 0, 0],
  raiseLow: [-11, -4, -8, -57, -53, -29, -44, -18, 28],     // the hand up in front of the chest, palm to us
  raiseMid: [-49, -29, -12, -50, -53, 3, -12, -3, 11],      // the hand beside the head
  raiseHigh: [-21, -142, -47, -18, 39, -36, -4, 0, 16],     // straight up
  waveIn: [-56, -71, 6, 7, -48, -33, -21, 5, 9],
  waveOut: [-56, -79, 12, -16, -8, -27, -7, -13, 19],
  pointSide: [-72, 15, -7, 10, 16, 33, 0, 11, 5],
  pointForward: [14, -63, -26, -27, 45, -21, -23, 19, -7],
  pointUp: [8, -173, 6, 15, 35, 10, -9, 3, -6],
  clapShutLow: [4, 11, -32, 55, 4, -10, -45, -45, -22], clapOpenLow: [-9, 14, -25, 47, -12, -5, -34, -54, -17],
  clapShutMid: [6, -18, -1, 8, 16, -80, -45, -36, 23], clapOpenMid: [-13, 2, -16, 59, -24, -15, -37, -56, -33],
  clapShutHigh: [0, -25, -33, 34, -31, -38, -42, 2, 32], clapOpenHigh: [-13, -25, -15, 39, -56, -27, -28, 5, 41],
  shrug: [4, 26, -36, -30, -111, 58, 16, -23, 18],          // the 3D player's own shrug
  reachMid: [3, -21, -43, -30, 5, -13, -3, -3, 24],
  reachHigh: [4, -109, -27, -12, 29, -22, 1, 3, 22],
  reachLow: [21, -93, 27, -8, 48, 1, -5, -11, -1],          // with the body bent over (spine 60)
  carry: [8, -15, 0, 53, -26, 22, 0, -18, -4],              // something held at the waist
  onThigh: [3, 5, -7, -46, -21, -69, -20, 11, 20],          // sitting on a chair, the hand on its thigh
  onThighLow: [-24, 46, -59, -91, -42, -24, 2, 20, 8],     // sitting low, the knees above the hips
  onThighHigh: [11, -7, -5, -39, 32, -45, -36, 5, 7],       // sitting high, the thighs sloping down
};
/** Between two poses: f 0 is a, 1 is b. */
const p3gMix = (a, b, f) => a.map((v, i) => v + (b[i] - v) * f);
/** The character's own side ("right" or "left") as the parts' ending: its right hand is on the screen's left, "-l". */
const p3gSide = (own) => (own === "right" ? "l" : "r");
const p3gSides = (hand) => (hand === "both" ? ["l", "r"] : [p3gSide(hand)]);
/** One arm's three parts in a pose, as {part: {deg, swing, twist}}. */
function p3gArm(side, pose) {
  const flip = side === "l" ? -1 : 1, out = {};
  ["arm", "forearm", "hand"].forEach((part, j) => { out[`${part}-${side}`] = { deg: flip * pose[j * 3], swing: pose[j * 3 + 1], twist: flip * pose[j * 3 + 2] }; });
  return out;
}
/** A hand's fingers: all straight, a fist, or pointing with the index finger (how: 0 to 1 of the way there). */
function p3gFingers(side, shape, how = 1) {
  const curl = { point: { thumb: 35, index: 0, middle: 82, ring: 82, pinky: 82 }, grab: { thumb: 40, index: 62, middle: 66, ring: 68, pinky: 70 } }[shape];
  return Object.fromEntries(Object.entries(curl).map(([f, deg]) => [`${f}-${side}`, { deg: deg * how }]));
}
