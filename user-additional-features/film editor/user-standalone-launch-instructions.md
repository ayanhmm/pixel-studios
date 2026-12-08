# Opening the film editor on its own

You need Java 21 or newer and ffmpeg (the same as Pixel Studios).

1. Make sure this folder sits directly in `Pixel Studios/user-additional-features/` (not in a folder inside it).
2. Open Terminal and go to this folder:

   ```bash
   cd "Pixel Studios/user-additional-features/film editor"
   ```

3. Start it:

   ```bash
   ./start.sh
   ```

4. Your browser opens the film editor at <http://127.0.0.1:8790/addon/film-editor?alone=1>. If it doesn't, open that address yourself.
5. To stop it, press **Ctrl+C** in Terminal.

- **Another port:** `./start.sh 8800` (then open `http://127.0.0.1:8800/addon/film-editor?alone=1`).
- **Without opening the browser:** `NO_OPEN=1 ./start.sh`.
- **Start:** ＋ New project, pick its shape, then 📁 Bring in files (videos, sounds, pictures) and drag them onto the tracks.
- **Your projects** and the files you bring in are kept in this folder's `user-data/film-editor/`; ⬇ Export saves an mp4 in the project's `exports/` folder and shows it in Finder.
- **Keys:** ⌨ in the editor's top bar lists them (Space plays, S splits, Delete deletes, ⌘Z undoes).
