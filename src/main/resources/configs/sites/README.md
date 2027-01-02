# Built-in sites

One file per site, `<category>/<id>.json`. The categories: `video` (AI sites that make video), `image`, `audio`,
`removal` (cuts a picture's subject out), `video-removal`, `scoring`, `caption`, `clipping`, `render`. The folder is for
finding a file; what the studio goes by is the file's `kind`.

The built-in **open APIs** aren't here: they're in the open apis add-on
(`user-additional-features/open apis/user-accessible-apis/<api>/…/resources/configs/sites/`).
Your **own** sites are added in the app (Connections > any section > +) and kept in `user-data/connections/sites/`.

## Fields

| Field | Meaning |
|---|---|
| `id` | The site's id: the file's name without `.json` (its name in lower case with dashes, e.g. "Google Flow" is `google-flow`). Projects point at it. |
| `name` | As shown. |
| `url` | The address the studio opens (`https://`). |
| `freePlan` | Video websites: what the free plan gives (shown in the app). |
| `description` | Every other site: the same text. Scorers start it with what they score ("Images:", "Video:", "Audio:"). |
| `notes` | For whoever reads the file; not shown. |
| `usageNotes` | What it's good for, what to watch out for and how to use it: a list of text lines, shown as Usage notes in the pop-up and read by Auto-pilot and MCP. The owner's own notes take their place (kept in `user-data/connections/site-settings/`). Only say what the site's own pages or a test showed. |
| `logo` | (2027-01-02) Its picture, by a short name: small letters, numbers and dashes, the PNG's file name without `.png`. Found in this order: the owner's own icon, an installed add-on's `logos/`, `static/graphics/company-logos/` (a company's logo several connections show), `static/graphics/site-logos/`. Every built-in site names one (`GraphicsTest`), unless it has none yet; one the owner adds himself needs none. |
| `plan` | `free`, `free + paid` (when left out) or `paid`. |
| `domains` | Extra download domains. Your Mac tags every download with the page it came from; it is matched to a site by the site's own domain (e.g. klingai.com) plus these, for sites that serve their files from a different one. |
| `order` | The place in the list: lowest first (the studio's sites, then each add-on's in folder order, each by its own `order`). The shipped ones go in tens, so a new one fits between two. |
| `kind` | The section of Connections: `video`, `clipping`, `captions`, `audio`, `images`, `scoring`, `background-removal` or `render`. |
| `type` | `website` (when left out) or `api` (an open API, free with no account; shown under Open APIs). |
| `media` | A scorer or remover: which files it works on, a list of `image`, `video`, `audio`. Left out, it's read from the start of the description, else pictures. |
| `testUrl` | An open API: what Test (in its card) asks to check it answers (a small search); left out, `url` is asked. |
| `testBody` | JSON text sent with the test, which is then a POST (as a GraphQL API needs). |
| `status`, `checkedOn` | `running` or `not running`, and the day it was checked. Not shown. |
| `limits` | The default limit, `{"count": 6, "per": "day", "note": "…"}`: `per` is `hour`, `day`, `week` or `month`; `count` 0 = no limit. Estimated from each free plan in November 2026; the owner can change it in the site's pop-up (kept in `user-data/connections/site-settings/`). |
| `watermarks` | Where the free plan's downloads carry a visible mark: `areas` (`{label, x, y, w, h}` in % of the picture, x and y the top-left corner, drawn for a vertical 9:16 video; sizes are estimates, and only sites whose corner is stated somewhere have one), `note` (how sure), `times` (parts of the video with a mark on the whole picture, `{from, to, end}` in seconds, `end` true = counted back from the end; new clips are trimmed or cut there) and `times_note`. Researched November 2026 (timed marks 2026-11-27: only CapCut has one). The owner's own areas (kept in `user-data/connections/site-marks/`) win. |

## What was checked, and when

Free plans change often: check each site.

- **video:** the notes were true by late 2026 as far as review sites said.
- **clipping** (cut long videos into shorts; used by clipping projects): checked against each site's own pricing page on
  2026-11-26. Every free plan adds a watermark or limits quality, and every official API is paid, so the studio only
  opens these for you.
- **caption** (add animated captions to a finished video; on a video's page, Final video > Captions exports the video,
  opens the site and picks up the captioned download): researched 2026-11-27 from each site's pricing and help pages;
  do a test export first.
- **audio** (music and voiceovers for a video's Components > Audio; download from the site, then add the file in
  Catalog > Audios): researched 2026-11-27. Check each track's licence before posting on a monetised account.
- **image** (thumbnails, characters, places and things; download, then add the picture in Catalog > Images): researched
  2026-11-27. Check each site's terms before using free images on a monetised account.
- **removal** (a transparent PNG, for props without a background): checked 2026-11-29. A remover on this Mac (Locally
  hosted, role cutout, e.g. Apple Vision, built into macOS) is private, free and fast.
- **video-removal** (a video's background made transparent, green or new): checked on each site's own page on
  2026-11-29. None gives free, unlimited removal without a watermark. Unscreen shut down on 2025-12-01 (its address goes
  to Canva's tool).
- **render** (renderers turn a described scene, a JSON timeline, template, HTML or code, into a finished video; HyperFrames
  on this Mac is listed with them): checked on each tool's own pricing, licence or docs page on 2026-11-30.
- **scoring** (rate a generation against what it was meant to show; not used by projects yet): free Hugging Face Spaces
  can sleep, move or break; their state was checked on 2026-11-28.
