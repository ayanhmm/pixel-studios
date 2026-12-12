# Lip sync's dictionary

- `cmudict.txt.gz`: the CMU Pronouncing Dictionary (github.com/cmusphinx/cmudict, `cmudict.dict`, sha256 81917843c7f44ce2b094ac63873c2c7a4cf802040792c455ba3ca406891c3d22), made smaller for the studio: the first pronunciation of each word only, its stress marks and comments taken off, one word per line ("word SOUND SOUND…"), gzipped. 126,052 words.
- `LICENSE`: the dictionary's own licence (BSD-style, Carnegie Mellon University), which has to travel with it.

`pixelstudios.lipsync.Phonemes` reads it once, the first time a voice's mouth shapes are worked out.

The nine mouth shapes (A to H, X) follow the naming of Rhubarb Lip Sync by Daniel Wolf (MIT licence, github.com/DanielSWolf/rhubarb-lip-sync). None of its code is used or copied.
