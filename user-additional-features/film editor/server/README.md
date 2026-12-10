# Film editor: server

`FilmEditorAddOn` plugs it into the studio; `FilmEditor` answers its routes.

- `reel/`: a studio video as a timeline; opening and saving the edit.
- `validation/`: checks of an edit.
- `export/`: what to render, where placed pieces sit, ffmpeg and saved versions.
- `projects/`: the editor's own projects and files brought in.
