# Open APIs

## Open APIs: free services the studio uses

The studio searches these free, open services for you, with no account, no key and no cost. Thanks to the people who run them, and to everyone who shares their work there.

| Service | What it gives you | Where in the studio | Its address (in its folder's `resources/configs/addresses.json`) | Licences you'll see |
|---|---|---|---|---|
| **[Wikimedia Commons](https://commons.wikimedia.org)** (Wikimedia Foundation) | Over 100 million free pictures, photos and SVG drawings: the library behind Wikipedia | Catalog → Images → ＋ Add → Online libraries | `commonsApi` (wikimedia commons api) | CC0, public domain, CC BY (and CC BY-SA when you ask) |
| **[Wikimedia Commons videos](https://commons.wikimedia.org/wiki/Category:Videos)** | Free videos (time-lapses, nature, space, cities, old films), saved at the quality you choose | Catalog → Videos → ＋ Add → Online libraries | `commonsApi` (wikimedia commons api) | CC0, public domain, CC BY (and CC BY-SA when you ask) |
| **[Openverse](https://openverse.org)** (WordPress) | Over 800,000 openly licensed music tracks, sound effects and ambience | Catalog → Audios → ＋ Add → Online libraries | `openverseApi` (openverse api) | CC0, public domain, CC BY (others when you ask) |
| **[CREMA-D](https://github.com/CheyneyComputerScience/CREMA-D)** (through Hugging Face's free dataset search) | 7,442 short recordings of real actors sounding angry, sad, afraid, happy, disgusted or calm: the emotion for a line, not a voice to copy | Catalog → Audios → ＋ Add → Online libraries | `cremadApi`, `cremadDataset` (crema-d api) | Open Database License: commercial use allowed, with credit |
| **[LottieFiles](https://lottiefiles.com)** | Thousands of free vector animations made by animators | Catalog → Images → ＋ Add → Online libraries | `lottieApi` (lottiefiles api) | Lottie Simple License |
| **[Openverse images](https://openverse.org)** (WordPress) | Hundreds of millions of openly licensed photos and illustrations | Catalog → Images → ＋ Add → Online libraries | `openverseApi` (openverse api) | CC0, public domain, CC BY (others when you ask) |
| **[NASA Image and Video Library](https://images.nasa.gov)** (NASA) | Pictures and videos of space, the Earth and missions; a video's size is shown before you save it | Catalog → Images and Catalog → Videos → ＋ Add → Online libraries | `nasaApi`, `nasaFiles` (nasa api) | NASA's media guidelines: credit NASA; items that name another owner are left out unless you ask |

They're also listed in **Connections → Video**, **Connections → Audio** and **Connections → Images** under **Open APIs**, with the **Hugging Face Spaces API** in **Connections → Scoring**. The other built-in open APIs are there too: background removal (BiRefNet, RemBG and others) and renderers (Shotstack, Remotion and others). All of them, libraries or not, are folders in `user-additional-features/open apis/` that you can take out (see **Add-ons**); the **+** beside the **?** on those lists says whom to ask for more.

**How to use them:**
1. Open the search box (each starts closed), type one or two words (*tiger*, *temple bells*, *moon*), and use the filters beside it.
2. **Save** what you like: it goes into your images or audio with its licence, creator, source page and credit line. Saving the same file twice doesn't make a copy.
3. Use it like any of your files: in a video's images, a scene, a thumbnail or a video's sound.
4. **Credit:** where a licence asks for it (CC BY), copy the credit line into the caption or description. Even where it isn't needed (CC0, Lottie), crediting is kind.

**How the studio talks to them:** your Mac's studio sends the searches and downloads (the page itself never does), only when you press Search or Save. Results show their previews straight from the service. Each service allows only so many searches in a while; if one says "too many", wait a minute. Their addresses live in the config files of their own folders only, so a moved service can be fixed there without changing the app.

**Free tools inside the app** (not online services; credited here too): **lottie-web** by Airbnb (MIT licence) plays the animations; **HyperFrames** by HeyGen (Apache 2.0) turns scenes into video on this Mac (see **Local models**).
