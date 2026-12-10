# Publishing: server

The server part of the Publishing add-on.

- `Connections.java`: Keeps an eye on every platform sign-in so an expired one is noticed before an upload, not during it
- `Publish.java`: Uploading a video to one platform account in the background, and fetching stats, per account
- `PublishingAddOn.java`: The publishing add-on: what every platform shares (uploading, scheduling, stats, accounts, sign-in checks)
- `Scheduling.java`: Scheduled posting
