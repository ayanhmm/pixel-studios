# Plan: configs and ideas behind a storage layer (2027-01-01; approved with the owner's spec of 2027-01-01, done 2027-01-02 in the PR after #45)

**Why.** The owner wants to host the studio one day, and to change configs without updating the code. For now no database: the code asks a storage class for things, and that class reads today's JSON files. A database version can take its place later.

**What the user sees:** nothing new, except that one fault is fixed (B, point 3). No saved file changes place or shape.

Two parts, each its own commit: **A. Configs**, then **B. Ideas**, the first kind of user data to try the pattern on.

## A. Configs

### Today
- `ConfigRegistry` reads each configs folder once at start, through `ConfigFolder`. A file in `user-data/configs/` replaces the shipped one whole; the tests' folder wins over both.
- Six places open config files by themselves:

| Reader | File | When it reads |
|---|---|---|
| `Scenes` | `options/render-options.json` | once, when first needed |
| `SoundTriggers` | `catalog/sound-cues/` (2027-01-02, was `options/sound-triggers.json`) | at start, and the person's own when they change |
| `VoiceActing` | `options/voice-directions.json` | once, when first needed |
| `AutopilotMemory` | the add-on's `memory.json` | every time |
| `AutopilotIssues` | the add-on's `issues.json` | every time |
| `IndexDao` (semantic search) | the add-on's `semantic-index.json` | every time |

### The new shape (package `config`)
```java
/** Where config entries come from. */
public interface ConfigSource {
    Optional<ConfigEntry> one(String owner, String name);   // "" = the studio, or an add-on; "options/render-options"
    List<ConfigEntry> all(String owner, String kind);       // every entry under "sites", in name order
}
/** from: how an error names it, such as the file's path. */
public record ConfigEntry(String name, Object value, String from) {}
```
- `JsonConfigSource` is today's `ConfigFolder`, with the same order of folders.
- `SiteConfigReader`, `AddressConfigReader`, `ProviderConfigReader` and `FeatureFlags` take entries instead of paths. Their checks and error messages stay.
- The six readers above ask the source. The three that read every time still do, so an edit to those files keeps working without a restart.
- `Config.get(...)`, `BUILTIN_SITES`, `siteLimits()` and the rest stay, so the code that uses them doesn't change.

### Stays in files
- `server/server.json`: needed before any database can be reached.
- Each add-on's `addon.json`, the help texts, and the models' own files (`pixel-host.json`, `online-model.json`): they belong to their folder's code. They can move later.
- The person's own feature switches (`user-data/settings/feature-flags.json`) are user data, not config. They move with the settings.

### Page or server only
Each kind is marked `PAGE` or `SERVER` in one list. A kind not in the list is `SERVER`. Today it is a label with one test: nothing marked `SERVER` is in `/api/state`. User roles can be added to it once there is a sign-in. Keys and passwords never go through this class.

### One small difference
The three `options` files ignore a copy in `user-data/configs/` today. Through the source, such a copy would count, as the configs README says it does for every file. The owner has none, so nothing changes now.

## B. Ideas

### Today
- `Store.IDEAS` holds every idea in memory, and six classes read it (`Ideas`, `IdeaServiceImpl`, `StudioRoutes`, `BinServiceImpl`, `Reread`, and `StartUp`, which fills it).
- Code changes the idea in memory and then saves it. So a refused edit can leave part of itself behind: send a new colour with notes that are too long, and the edit is refused, but the colour has already changed in memory and is saved with the next edit. Found by reading the code; the first step is a test that shows it.

### The new shape
```java
public interface IdeaStore {
    List<Stored> all(Who who);
    Optional<Stored> one(Who who, String id);
    Stored add(Who who, Map<String, Object> idea);
    Stored save(Who who, Map<String, Object> idea, long version);   // refused when it changed meanwhile
    void remove(Who who, String id);
}
record Stored(Map<String, Object> idea, long version) {}   // a copy
public record Who(String id) { public static final Who OWNER = new Who("owner"); }
```
1. **No file paths** in the interface.
2. **Who is asking** goes from the route to the service to the store. It is always `Who.OWNER` for now, and nothing is refused because of it. An idea's file doesn't store an owner yet.
3. **Copies.** What you get can be changed freely; only `save` keeps it. This fixes the refused-edit fault.
4. **Versions** are a counter in memory, so saved files stay the same. The API doesn't ask for one yet: requests still run one at a time under `Store.LOCK`.
5. **Errors.** A store that can't be read or written throws `StorageException`, answered as a plain message.

`JsonIdeaStore` keeps the ideas in memory, as now, and saves with `StoreFiles.writeJson`. So earlier versions, "wait for Save" and the page's updates work as before. `Store.IDEAS` is removed.

### Left on files for now
- **Recently deleted and backups** move and copy files. `IdeaFiles` stays for them alone. After a restore, the store is told to read that idea again.
- **Ideas' pictures** stay with `Images`. File storage is a later step.

## Checking it
- **One set of tests for any idea store**, run on `JsonIdeaStore` and on a small `MemoryIdeaStore` kept in the test code: add, read, save, remove, changing a copy without saving, an old version refused, a missing id. `IdeaServiceImpl` is then tested on both, except for deleting and restoring, which still need files.
- **Configs the same way:** `JsonConfigSource` and a `MemoryConfigSource` must load the same registry.
- **Before and after:** `/api/state` and every idea's answer compared on a copy of a test data folder. They must be the same.
- **Layout guard:** outside `config`, no code opens a file under `configs/`; outside the store and the files named above, no code uses `IdeaDao`.
- **Groups to run:** `unit`, `layout_guard`, `settings`, `sites`, `addons`, `ideas`, `bin`, `outline`, `saving`, `disk_reads`, and the Auto-pilot and semantic search groups. The number of files read at start must not rise.

## Order of work
1. A test that shows the refused-edit fault.
2. A: the interface and `JsonConfigSource`; then the readers; then the six stray ones; then the label.
3. B: the interface, both stores and their tests; then the service and routes; then remove `Store.IDEAS`.
4. Docs: the package READMEs, `architecture.md`, `config-or-code.md`, `status.md`, `history.md`.

Each part can be undone by itself. The live studio needs one restart at the end.

## Not in this plan
A database, sign-in, roles, changing configs while the studio runs, a history of config changes, and any other user data. After this, look at how the code reads before doing the Catalog, templates, settings, projects and videos.

## For the owner to decide
Is it right that a copy of an `options` file in `user-data/configs/` counts from now on? Suggested: yes.
