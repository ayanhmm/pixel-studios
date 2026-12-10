# The files on disk.

`Store` (with `StoreLoader`, `StoreSaves`, `StoreChanges`, `StoreFiles`) loads and saves everything, `Layout` says where each kind of thing lives in `user-data/`, `Records` answers questions about saved projects and videos, `Accounts`, `SiteData`, `TemplateData`, `ClipNames` hold what several packages read, `Bin` is Recently deleted, `backup/` is backups.

`StudioSettings`: the general settings, typed.
