// Measured materials for the Surface section (world-surface.js): data only, from the Physically Based database (physicallybased.info, CC0 1.0).
// colour is sRGB; metal 0..1; rough 0..1 (shine is 1 - rough); ior and clear (how much light goes through) where it has them. Names start with wd.
// (2027-01-02) the values are in lists/3d-measured-materials.json (data only); here they are read as they were written
const WD_MEASURED = (() => { const l = wdLists()["3d-measured-materials"] || {}; return { about: l.about, source: l.source, licence: l.licence, materials: (l.materials || []).map(({ from, ...m }) => m) }; })();
