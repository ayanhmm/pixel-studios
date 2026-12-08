# Opening the 3D characters on its own

You need Java 21 or newer and ffmpeg (the same as Pixel Studios).

1. Make sure this folder sits directly in `Pixel Studios/user-additional-features/` (not in a folder inside it).
2. Open Terminal and go to this folder:

   ```bash
   cd "Pixel Studios/user-additional-features/3d characters"
   ```

3. Start it:

   ```bash
   ./start.sh
   ```

4. Your browser opens the 3D characters at <http://127.0.0.1:8787/addon/3d-characters?alone=1>. If it doesn't, open that address yourself.
5. To stop it, press **Ctrl+C** in Terminal.

- **Another port:** `./start.sh 8800` (then open `http://127.0.0.1:8800/addon/3d-characters?alone=1`).
- **Without opening the browser:** `NO_OPEN=1 ./start.sh`.
- **Your characters** are kept in this folder's `user-data/`.

It needs the **3D player** folder beside this one (`Pixel Studios/user-additional-features/3d player/`), Python 3 with numpy and Pillow (`pip3 install numpy pillow`),
and MakeHuman's data in this folder's `user-data/makehuman-source/`.
