# Opening the cover maker on its own

You need Java 21 or newer (the same as Pixel Studios).

1. Make sure this folder sits directly in `Pixel Studios/user-additional-features/` (not in a folder inside it).
2. Open Terminal and go to this folder:

   ```bash
   cd "Pixel Studios/user-additional-features/cover maker"
   ```

3. Start it:

   ```bash
   ./start.sh
   ```

4. Your browser opens the cover maker at <http://127.0.0.1:8788/addon/cover-maker?alone=1>. If it doesn't, open that address yourself.
5. To stop it, press **Ctrl+C** in Terminal.

- **Another port:** `./start.sh 8800` (then open `http://127.0.0.1:8800/addon/cover-maker?alone=1`).
- **Without opening the browser:** `NO_OPEN=1 ./start.sh`.
- **Making a cover:** pick a cover template, type the title, choose a background picture and up to three character pictures from your Mac, set the colours, then ⬇ Download the cover (a 1280×720 PNG).
- **Your own cover templates** (＋ Save as my template, inside the studio) are kept in this folder's `user-data/cover-maker/templates/` when it runs on its own.
