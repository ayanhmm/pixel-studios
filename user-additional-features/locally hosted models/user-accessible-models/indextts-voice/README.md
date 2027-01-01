# IndexTTS: one voice, with an emotion borrowed from another recording

Speaks a line in the voice of the voice card's sample, with the feeling of a second recording: an actor's, any sound of the Library, or the same line acted by Qwen3-TTS voice design. The voice stays one person while the emotion changes. English only.

## The exact version

**IndexTTS 2.5, 8-bit MLX (vanch007/mlx-indextts2-2.5-8bit), with mlx-indextts be20a330eafc**

This is the version the program here was written for. The setup fetches exactly it, never the newest.

Used on the owner's 8 GB M1 since 2026-12-31. The setup's own download was not run again after it was written: the owner's copy was moved in from the earlier test, and its files match the checksums.

## What it needs

| | |
|---|---|
| Runs on | A Mac with Apple silicon (M1 or newer) only. |
| Install first | Python 3.11 |
| Room on the disk | about 3.6 GB |
| Memory while it works | about 3 to 3.4 GB at its highest (measured) |
| Time | about 20 to 30 s a line on an 8 GB M1, once the recordings have been listened to; 1 to 2 minutes for the first line, or when other apps fill the memory |
| Licence | bilibili Model Use License (the model): read `weights/index/LICENSE` before you earn with it. MIT (the code, w2v-BERT 2.0), Apache 2.0 (CAM++) |
| Fetched from | huggingface.co (vanch007, funasr, facebook), raw.githubusercontent.com, pypi.org |

## Set it up

**In the studio:** Connections → Audio → ＋ Create → Agents, under Quick setup: press **Set up** beside it. It says what will be downloaded, does nothing until you agree, and adds the model when it is done. The card's **Test** can't try a voice copied from a sample: make a scene's voice with it instead.

**Or in a terminal**, from the Pixel Studios folder:

```bash
python3 "user-additional-features/locally hosted models/user-accessible-models/setup.py" indextts-voice
```

Then Connections → Audio → **＋ Create** → **Agents**, press **Add** under Your own model, type `indextts-voice`, **Autofill**, **Add**.

## What goes in `user-data/models/indextts-voice/`

`weights/` (`index`, `campplus`, `w2v-bert`: about 2.6 GB), `code/` (the parts of mlx-indextts it uses) and `.venv/`. To remove the model: take its card out of Connections, then delete that folder.

## Use it

Give the voice card a **voice sample** (5 to 15 s, one person, calm and clear; your own voice or one used with permission). In a scene's **Clip voice**, each line has **Emotion recording**. Left empty, Qwen3-TTS voice design acts the line first when it is set up. **Strength** is how much of the feeling is borrowed.

**Credit:** "Voices made with IndexTTS 2.5 (bilibili)". An actor's recording from CREMA-D has its own credit line on its card.

## Use less memory

The card's Settings → **Memory**: **Low memory** (default) loads the model for each line and lets its first half go before the sound is made. **Faster** keeps it loaded between lines, about 4 GB.

## If something goes wrong

- **"Give the voice card a sample"**: add a voice sample to the voice card.
- **It refuses Hindi**: use goonj, or Indic-Mio for a sampled voice.
- **The disk is nearly full**: it stops below 1.2 GB free, since the Mac then has no room to swap.
- **Port 9118 is in use**: give the card another port in Settings → Edit its settings.
- Anything else: the card's **Log** has the last lines it printed.

## Checksums (SHA-256)

The setup refuses a file that doesn't match.

| File | SHA-256 |
|---|---|
| `code/LICENSE` | `54ae94cdbc4f164b12a826a001b2aef9dae187846b7b382878a3515684c81f34` |
| `code/mlx_indextts/speaker_cache_v25.py` | `8ff1a7de2137432095f6af1c985b2a7feefd54d2cb73c0cd077a9e2c2d8c8a62` |
| `code/mlx_indextts/config.py` | `88b07e975b26a0cfc5f3d7ccbd8080a1306134380756c658a0d2b647ddf94f74` |
| `code/mlx_indextts/generate_v2.py` | `2f363022dc35dfd2b2d512a1f06ad0ebf328e93e45673e47b4ce3b1b5ec8633f` |
| `code/mlx_indextts/generate.py` | `c959663bbe1a60c15f92868160b25f219cf0781366d2ead81592859b49d0a1a7` |
| `code/mlx_indextts/emotion2vec.py` | `ce7693698aa2104aa766f815079f014c57576d9f2374d78fdcadcd8d5fb8e9bf` |
| `code/mlx_indextts/normalize.py` | `d8476a5900c42c3f5bf5ccf80c911f06dafe3e8a5703a597b1da4070c9dec8fb` |
| `code/mlx_indextts/__init__.py` | `fc4c7eee87929021e7d136054f8e64d95586e134ededb1585b662fa5f9dd6875` |
| `code/mlx_indextts/tokenizer_v25.py` | `42392f30e1c7c4069d39d523e278a00991d0d7005b229685f1e40373399ef860` |
| `code/mlx_indextts/runtime.py` | `dc5a4f7f322eca5f6f05f3a9ca6b3449542852c4c21e9f11f48420d168dbb142` |
| `code/mlx_indextts/tokenizer.py` | `da5e09abc382106f671a8594233dc85532f5a4809f0d63ca7949f0d252c1b030` |
| `code/mlx_indextts/model_manifest.py` | `753bb4d1e69e3e0bce90b1707a220a96ad7a1fb1685e804cabdaa4f4ba2b9812` |
| `code/mlx_indextts/text_frontend_v25.py` | `0cf326fba7527829a8e7c424da54ff19e1c32caf0c733eddb253bfc1eae11222` |
| `code/mlx_indextts/generate_v25.py` | `edb1e177fc1b9795dbb699ce4f21137880828552a75edf0ff24cf2f2ce4f3f48` |
| `code/mlx_indextts/mel.py` | `641f51db2afdd2810f58b6596b51ebde3541b8ec78e248f28a5f54d0a108db47` |
| `code/mlx_indextts/model_version.py` | `c9a906f44b227efc96efb49b37e9b7c57df043d19a19787740cdd2d66671ce50` |
| `code/mlx_indextts/japanese_v25.py` | `1c9af830027996159c99f2f83d6c1b665e3eb52d936f0a713670a7cdcd3e9754` |
| `code/mlx_indextts/normalizer_v25.py` | `a4ae8a9cf2850d63b86560481cf1777a8f9d44128c5aad23af2574921ad5de3b` |
| `code/mlx_indextts/performance.py` | `7ea537072fbecbf67c7175ca4b75dbe17f075853cfcc33356efcc1d13f58cbe6` |
| `code/mlx_indextts/qwen_emotion.py` | `448ffd59210215a0500941f1e63b481c022fdd2459404994ac12b02d8b666689` |
| `code/mlx_indextts/indextts/__init__.py` | `e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855` |
| `code/mlx_indextts/indextts/s2mel/__init__.py` | `e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855` |
| `code/mlx_indextts/indextts/s2mel/modules/__init__.py` | `e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855` |
| `code/mlx_indextts/indextts/s2mel/modules/audio.py` | `370ed819ace6b31a99eaee60fbe91941d665a665c37ab9319836dd1f9ff94ab0` |
| `code/mlx_indextts/indextts/s2mel/modules/campplus/__init__.py` | `e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855` |
| `code/mlx_indextts/indextts/s2mel/modules/campplus/DTDNN.py` | `fa92d64ad6521105005e2f57d748c1ff23b76538cf35bc99125adca42a673f8f` |
| `code/mlx_indextts/indextts/s2mel/modules/campplus/layers.py` | `51206e7e288635b5c532dbf2c461bb33483961275797d7265af7a906427fa4f3` |
| `code/mlx_indextts/indextts/utils/__init__.py` | `e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855` |
| `code/mlx_indextts/indextts/utils/maskgct_utils.py` | `c931b0e3eeaeab0643e9685fc2f65dfa61c190d3968069b21a9211bafd2c466e` |
| `code/mlx_indextts/indextts/utils/maskgct/__init__.py` | `e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855` |
| `code/mlx_indextts/indextts/utils/maskgct/models/__init__.py` | `e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855` |
| `code/mlx_indextts/indextts/utils/maskgct/models/codec/__init__.py` | `e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855` |
| `code/mlx_indextts/indextts/utils/maskgct/models/codec/amphion_codec/__init__.py` | `e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855` |
| `code/mlx_indextts/indextts/utils/maskgct/models/codec/amphion_codec/quantize/lookup_free_quantize.py` | `b6baa46ff6d81b821fe0328b52418da88a88d313cfc97e9d8c327ccd0227d86c` |
| `code/mlx_indextts/indextts/utils/maskgct/models/codec/amphion_codec/quantize/factorized_vector_quantize.py` | `9e180c4e9cd8f937b2302b5273845528c353b345c58ff620b64cc88ae0261f93` |
| `code/mlx_indextts/indextts/utils/maskgct/models/codec/amphion_codec/quantize/__init__.py` | `46d2c277370e281f841de714ca1db76feff051b704777631f1d31f06aba06383` |
| `code/mlx_indextts/indextts/utils/maskgct/models/codec/amphion_codec/quantize/vector_quantize.py` | `41d5d508dcbb074baab7010221d7740b41245c7c3adaef680b85d29208666548` |
| `code/mlx_indextts/indextts/utils/maskgct/models/codec/amphion_codec/quantize/residual_vq.py` | `956a934d51455465a65f36dd29d22e478ac1dd19d4be0542f3f6a7ec7010313f` |
| `code/mlx_indextts/indextts/utils/maskgct/models/codec/kmeans/vocos.py` | `635cf8930ab78fd78afeee50c6751094b00a548d2249083cf38a02a8f56b4bfc` |
| `code/mlx_indextts/indextts/utils/maskgct/models/codec/kmeans/__init__.py` | `e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855` |
| `code/mlx_indextts/indextts/utils/maskgct/models/codec/kmeans/repcodec_model.py` | `cd26a00710357666fc7cbb68bddca93310bf968f42c8bb7ad4e2e11457231488` |
| `code/mlx_indextts/models/attention.py` | `e662b60207cf0fd1bf206c8adb1cffac8809f42e0315466ad501d380343b3658` |
| `code/mlx_indextts/models/ecapa_tdnn.py` | `a4aedffb85ec0ad6ab008e812a9ebca498518c7f0b7d02774deaa1784124a849` |
| `code/mlx_indextts/models/bigvgan.py` | `24f3af827e9072a6ce08c9d7dd75cf847054027cb39be8f5d2cb35bae063854b` |
| `code/mlx_indextts/models/gpt2.py` | `873189c0711294e4daef7dcdfa5352b4d9b862ad114b1cb3f88dbe918e563408` |
| `code/mlx_indextts/models/perceiver.py` | `59986af865ab1aba3ed6806ae03ac539309cb5957f72e9ef89caeff7fed0f712` |
| `code/mlx_indextts/models/activations.py` | `333beda35deb500ed0c3c9e8a44767072be0f9413e5674a0e6d2d742af30a9e1` |
| `code/mlx_indextts/models/codec_v25.py` | `42975e9de2bed6055e1eca1e7ad12a334c159a6c5d3fa3c0f7c4328a0ecabe8f` |
| `code/mlx_indextts/models/__init__.py` | `b735ba298c3ab8461e961e1f10b2a55dae266c54e93e54551813b8b5e560fce8` |
| `code/mlx_indextts/models/gpt_v25.py` | `1a8c5283562449b6a96b04de37238a99a438de3a4332c7ece13fe4081778552d` |
| `code/mlx_indextts/models/bigvgan_v2.py` | `ca50950da99824dcae967e0424790377c75127ab5d41aa700b3a84b13c464a0e` |
| `code/mlx_indextts/models/gpt_v2.py` | `db29fe8181c7a6629c0b3f5f1abae6bcab9e8fd4b31fb93b317446c1966f821b` |
| `code/mlx_indextts/models/conformer.py` | `d41e2ffe8e32a6d8a21e955a7b2268c3801e9d56f1688f7be060ae21a9666c78` |
| `code/mlx_indextts/models/gpt.py` | `0e52d80f768ecab75bef510a609c551fbb317243938db0024122bd50c180c42a` |
| `code/mlx_indextts/models/s2mel/wavenet.py` | `7cbe9023b4465797c26561e9f22a80345e71bbbdb37b625c07ccc324936116a2` |
| `code/mlx_indextts/models/s2mel/cfm.py` | `99cabc77454cc5bc0fdef1a077bb96c137876a1c63de28f98d0362a15d60fe2b` |
| `code/mlx_indextts/models/s2mel/__init__.py` | `5cadae16133da3d371581312c1e66bc05854f424eb1edb2de385f5ee4604f6aa` |
| `code/mlx_indextts/models/s2mel/s2mel.py` | `2a4aacb87e2d964201c0ef6c148f4fae2badca53376fd0b8ba06561e6bd61fdf` |
| `code/mlx_indextts/models/s2mel/length_regulator.py` | `0ba2d6e6cee92be23e4bb0f6619f87b9c99e976be19bd0f3ee418c7112423d61` |
| `code/mlx_indextts/models/s2mel/dit.py` | `69cd93e6269fac7d3161d153f90707f416ebcfd7c49b145336f77f720fb0d8b3` |
| `weights/index/s2mel.safetensors` | `26f8c0d388716f1adfa29919d4b924683329cda470464786759e2461ffd5233f` |
| `weights/index/codec.safetensors` | `7ba36ba12dbc6f19adaf50bb4aebee2c4092526c7f4a56479ed1e72e2562009e` |
| `weights/index/LICENSE` | `e41645104f7e83d614d94daf93c452ebeaeca12415865b0f76cc02374ad3a223` |
| `weights/index/feat2.pt` | `9c4292e96dee535aea9a6206e9a0c856dd578dde9212acdb16dd3ada4d12bf80` |
| `weights/index/config.json` | `438e3e76610ddcc85f764cf0a06cde43df3937ac966dc2c199a52b5f9a7eee57` |
| `weights/index/gpt.safetensors` | `f4ba77be4e7b0c435a9812b326bb5ef91d1eb7001fd01c56c0aac614c2f4b2b3` |
| `weights/index/config.yaml` | `65d07de92a2c26843c14c797951613ef939593ae1e842f31ad7d9f2d04b6eb52` |
| `weights/index/wav2vec2bert_stats.pt` | `c9c176c2b8850ab2e3ba828bbfa969deaf4566ce55db5f2687b8430b87526ad2` |
| `weights/index/bigvgan.safetensors` | `e69b708e7faac5bc4907e050909419dea214d250b11729f80855c95016fea7b5` |
| `weights/index/feat1.pt` | `f219cb447d80216ba615666da2ff8d63ac544eee26657f3a7b278692bf7a67c4` |
| `weights/index/model_manifest.json` | `b528d2d736e41b24bb9be90b21aeaaa57e7f3c5c56af9ce7ae0f7c9a80696be7` |
| `weights/index/multilingual_zh_ja_yue_char_del.tiktoken` | `747979631e813193436aabcff7c1c235d37de8097b71c563ec8b63b7a515c718` |
| `weights/campplus/campplus_cn_common.bin` | `3388cf5fd3493c9ac9c69851d8e7a8badcfb4f3dc631020c4961371646d5ada8` |
| `weights/w2v-bert/preprocessor_config.json` | `8e6281aad64f97e40534135a59dcc5d33571efae376f2a25adf5551951897ab4` |
| `weights/w2v-bert/model.safetensors` (as made by `setup.py`) | `a2e6cfd4d41f4cc0e678e7fc5222fc504a432291b56dadc98f5d4c0bdc404411` |

## In this folder

- `pixel-host.json`: its name, port and start command, its Memory setting, and the setup's exact versions.
- `serve.py`: the host (the same file in every expressive voice host).
- `engine.py`: what this model is (name, limits) and how a line is cut into parts of at most 90 letters, so a long one needs no more memory.
- `model.py`: the model's own calls: listening to a recording, then saying a line in two halves.
- `shims/torchaudio/`: the few torchaudio functions the code calls, made from packages that are here already.
- `setup.py`: run by the app's setup; downloads the first 17 of w2v-BERT's 24 layers at half size.
- `requirements.txt`: the exact packages.
