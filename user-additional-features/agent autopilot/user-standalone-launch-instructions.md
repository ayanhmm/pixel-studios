# Opening Auto-pilot on its own

You need Java 21 or newer and ffmpeg (the same as Pixel Studios).

On its own, Auto-pilot runs a private studio of its own (this folder's `user-data/`): what it makes there stays there,
and your main studio is not touched. To work on your main studio's projects, use Auto-pilot inside the studio (left menu).

1. Make sure this folder sits directly in `Pixel Studios/user-additional-features/` (not in a folder inside it).
2. Open Terminal and go to this folder:

   ```bash
   cd "Pixel Studios/user-additional-features/agent autopilot"
   ```

3. Start it:

   ```bash
   ./start.sh
   ```

4. Your browser opens Auto-pilot at <http://127.0.0.1:8771/addon/agent-autopilot?alone=1>. If it doesn't, open that address yourself.
5. To stop it, press **Ctrl+C** in Terminal.

- **Another port:** `./start.sh 8800` (then open `http://127.0.0.1:8800/addon/agent-autopilot?alone=1`).
- **Without opening the browser:** `NO_OPEN=1 ./start.sh`.
- **First time:** connect a model with the page's **AI agents** link (Connections → AI agents), then start a chat.
- **Your chats, settings and keys** are kept in this folder's `user-data/autopilot/`; the private studio's projects and videos in `user-data/` beside it.
