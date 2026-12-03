# Opening the drawing desk on its own

You need Java 21 or newer and ffmpeg (the same as Pixel Studios).

1. Make sure this folder sits directly in `Pixel Studios/user-additional-features/` (not in a folder inside it).
2. Open Terminal and go to this folder:

   ```bash
   cd "Pixel Studios/user-additional-features/drawing desk"
   ```

3. Start it:

   ```bash
   ./start.sh
   ```

4. Your browser opens the desk at <http://127.0.0.1:8792/addon/drawing-desk?alone=1>. If it doesn't, open that address yourself.
5. To stop it, press **Ctrl+C** in Terminal.

- **Another port:** `./start.sh 8800` (then open `http://127.0.0.1:8800/addon/drawing-desk?alone=1`).
- **Without opening the browser:** `NO_OPEN=1 ./start.sh`.
- **Your drawings** are kept in this folder's `user-data/`.
- **More ready-made shapes:** add a pack to `user-readymade-shapes/` (see `README.md`), then open the desk again.
