# 3D scene maker: the page

The desk and its tabs; what each file holds is in the folder's [README](../README.md). `D` is the open desk (`scene-desk.js`): its scene, the built stage, the moment shown (`t`) and the camera when it was moved by hand (`free`). A tab draws itself from `D` and calls `D.changed("land" | "cast" | "shots")` after a change. Names start with `sc3`.
