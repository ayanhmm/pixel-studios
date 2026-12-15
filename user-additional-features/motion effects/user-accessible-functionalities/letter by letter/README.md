# Letter by letter (a motion effect)

Big text and captions come in one letter at a time (Fade in, Rise, Drop, Pop, Blur in, Spin, Wave), each letter delayed by Between letters and moved with the chosen easing. Letters are whole graphemes (Intl.Segmenter, plus virama joining), so Hindi conjuncts like क्ष stay together; a word of up to 14 letters never breaks, longer ones and scripts written without spaces (Thai, Chinese, Japanese…) can wrap between letters. Scripts whose letters join or read right to left (Arabic, Urdu, Hebrew…) come in as one piece on big text and are left as they are in captions. On big text every letter starts before the scene ends. On captions each word's letters start when the word is said; karaoke captions are left as they are (its settings aren't on karaoke blocks). Replaces the block's own fade for big text (a lower third keeps its bar).

Part of the Motion effects add-on (`../..`), id `letter-by-letter`. Its settings are in `addon.json` → `block_settings`.

- `addon.json`: the effect and its settings.
- `page/`: the effect (see its README).
