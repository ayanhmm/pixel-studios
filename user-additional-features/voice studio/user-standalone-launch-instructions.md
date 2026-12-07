# Opening the voice studio on its own

You need Java 21 or newer and ffmpeg (the same as Pixel Studios).

1. Make sure this folder sits directly in `Pixel Studios/user-additional-features/` (not in a folder inside it).
2. Open Terminal and go to this folder:

   ```bash
   cd "Pixel Studios/user-additional-features/voice studio"
   ```

3. Start it:

   ```bash
   ./start.sh
   ```

4. Your browser opens the voice studio at <http://127.0.0.1:8791/addon/voice-studio?alone=1>. If it doesn't, open that address yourself.
5. To stop it, press **Ctrl+C** in Terminal.

- **Another port:** `./start.sh 8800` (then open `http://127.0.0.1:8800/addon/voice-studio?alone=1`).
- **Without opening the browser:** `NO_OPEN=1 ./start.sh`.
- **Your voices** are kept in this folder's `user-data/`.
- **Lyrics:** type or paste them into the 📜 Lyrics box before you record: they scroll while you record and are saved (word-timed) with the voice.
- **Your own voices:** in a take's 🎭 Voice tab, set the sliders, then ＋ Save as my voice; they're in the Voice dropdown from then on (✎ Rename, 💾 Update it, 🗑 Delete). Kept in this folder's `user-data/settings/`.
