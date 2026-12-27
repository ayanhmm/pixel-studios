# The parts inside add-ons

Parts are small add-ons in their parent's `user-accessible-…` folder: the same `addon.json`, their own switch, removable one by one.

## 3D player → `user-accessible-features/`
| Part | Why it was added | Useful for |
|---|---|---|
| **3D character maker** | He wanted people in 3D that can act, without a heavy program. Bodies come from MakeHuman's free (CC0) data through our own converter | Body, face and clothes from sliders, saved as a picture any scene can use; worn ornaments |
| **Blocky characters** | "I want to add a new type of characters. The Minecraft world type" (2026-12-25), with "don't forget about our open licenses commitment". So: our own design and name | People, animals and a stalker in block style, own skins, the same talking and movements |
| **Blocky world maker** | Those videos "are based on some sort of 3D world. How can we integrate that into our app?" (2026-12-25) | Lands by day or night, from four cameras, and block props |
| **Movement maker** | Ready movements never cover everything; he asked for one a person can use by sliders, not only agents | Walks, fights, gestures, poses, or import a movement |
| **Prop maker** | "Write our own prop maker instead … with no licence strings at all" (2026-12-09) | Swords, wheels, thrones, crowns; or build one from shapes, with named parts that can move |
| **Sculta prop maker** | "plus add sculta aswell so user can use both or whichever one he is allowed" (2026-12-09). It is GPL, so it stays apart | Harder shapes with real cut-outs |

**Learn from it:** two ways to do one thing are fine when they differ in licence or skill, shown side by side as cards with a credit. Group makers as: from a skeleton, from scratch, a movement.

## Open APIs → `user-accessible-apis/`
| API | Offers | Why |
|---|---|---|
| **Wikimedia Commons** | Pictures and SVGs; videos | Real, free pictures and moving backgrounds, no key |
| **Openverse** | Pictures; sounds | Sounds and music with clear licences |
| **NASA** | Pictures; videos | Real footage of space, no key; its size is known before saving |
| **LottieFiles** | Animations | Animals and things that move by themselves |
| **Hugging Face Spaces** | Cutting out picture and video backgrounds; scoring | Free models to try, listed as cards |
| **Renderer APIs** | Services that draw a described scene | So a different renderer can be chosen |

**Learn from it:** filters the source lacks are added by us (a "no background" check for props). Searches run through the server, never straight from the page.

## Publishing → `user-accessible-dashboards/`
**Instagram** and **YouTube**: one folder each, because each has its own sign-in, rules and guide. The shared part (upload, schedule, numbers) is written once.

## Smart overlays → `user-accessible-functionalities/`
| Part | Shows |
|---|---|
| **Quiz** | A question, options, a countdown, then the answer |
| **Timeline** | Dated points along a line that draws itself |
| **Chart** | Bars, a line, or a number counting up |
| **Comic panels** | Two to four panels with speech bubbles and a moving camera |
| **Map** | Pins, labels and a route |
| **Manim clips** | Maths step by step, made by a separate free tool the user sets up once |

## Motion effects → `user-accessible-functionalities/`
**Letter by letter**, **Drawn lines**, **Morph** and **Motion paths**. Whole letters are kept together, so Hindi reads correctly.

## Locally hosted models → `user-accessible-models/`
Recipes, not models: the app ships none. **Goonj** and **Kokoro** (voices, Hindi and English), **Whisper** (word timing), **HyperFrames** (draws scenes into video), **Anything V3** (pictures), **Apple Vision** (background removal on a Mac), **rembg** (the same for Windows).

## Agent autopilot → `user-accessible-functionalities/`
"all the permissions you have, group them appropriately so that their functionalities can be segregated aswell" (2026-12-08). Each folder is a group of tools with one permission (Allowed, Ask me, Never), a `?`, and a place in Settings. Without a folder, its row says who to ask.

| Group | Why |
|---|---|
| Reading the studio; reading the guides; looking at pictures; looking at 3D objects | So it knows before it acts, and checks what it made by eye. They change nothing |
| Writing video documents | Drafts first, checked, before anything is made |
| Creating videos and projects; scenes and video settings; pictures and cards | The main work |
| Drawing pictures; 3D characters; 3D props, worlds and movements; blocky 3D art; covers; movements and movable parts; templates and blocks | "all functionalities that the website provides, the agent should have option to access them" (2026-12-08) |
| Voices; sounds and music; film editor; watermarks | The rest of the tools |
| Building videos; watching compiled videos | Make it, then look at the result and say what to fix |
| Reviews | "Auto-pilot can be told to fix all open comments"; only the owner marks one resolved |
| Publishing; deleting | Risky, so they ask |
| Importing studio packs | A pack can hold instructions, so it asks first (2026-12-26) |
| Changing instructions, styles and guides | It can improve its own guides, with permission |
| Ideas; models on this Mac | Small helpers |
| Testing the studio | An agent reads a test case, follows it and saves what it saw (2026-12-27) |
| Workflows | Chains of steps, each with its own tools, models and checks |
| MCP server | Other AI assistants on this computer use the same tools |
| Debugging; raising issues | Find out why a chat went wrong, and report it |

**Learn from it:** split tools by what can go wrong, not by code. A tool whose add-on is missing isn't offered, and the group says what it needs.

## Workshop
All makers in one menu: the add-ons' tools directly, not hidden in a Catalog pop-up. "this should allow you direct access to the addon tools like drawing desk, voice studio, etc" (2026-12-18). First called Tools. Its pages use the same layout as every other page, and give the user the work, not a list of what already exists.

**Since 2026-12-25** it is a page, not a menu: every tool as a card with what it does and buttons to start it, and a second side column listing the tools on every tool's page. A drop-down, and then a row of tabs for related tools, were both turned down ("The tab changes I don't like"). Tabs came back inside each tool: Overview, then its desk or makers.
