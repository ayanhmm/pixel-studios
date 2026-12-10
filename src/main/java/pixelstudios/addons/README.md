# How add-ons plug in.

`AddOns` finds each `addon.json`, makes its server class, and holds the interfaces add-ons implement; `AddOnData` is what they add to the studio. The core reaches an add-on only through these; each add-on's code is in `pixelstudios.addons.<name>`, in its own folder under `user-additional-features/`.
