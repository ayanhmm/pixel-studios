# Publishing to YouTube: server

The server part of the Publishing to YouTube add-on.

- `YouTube.java`: YouTube through the YouTube Data API v3: Google sign-in ("Desktop app" OAuth with PKCE) once per channel, all channels sharing one Google Cloud app
- `YouTubeAddOn.java`: Publishing to YouTube: its side of the publishing add-on (Publish.Channel), a video's title and settings, its project settings, the Google app
- `YouTubeSignIn.java`: Signing in to YouTube with Google, and calling it as the signed-in account
