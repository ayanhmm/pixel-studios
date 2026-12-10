# Starting the studio and answering the page.

`Main` starts it (`StartUp` reads user-data/, `HttpDoor` takes each web request); `Api` sends a request to its routes (`StudioRoutes`, `ProjectRoutes`, `ReelRoutes`, `BinRoutes`); `ApiState` is what the page reads; `Watcher` picks up new downloads.
