# IndicXlit: how guest names are spelled in Gujarati and Hindi

Amantran spells guests' names with **IndicXlit v1.0**, AI4Bharat's English-letters-to-Indian-scripts
model (MIT licence, © 2022 AI4Bharat; Madhani et al., *Aksharantar*, 2022). It runs on the phone
through ONNX Runtime, offline, from `android/app/src/main/assets/indicxlit/`.

| File | Bytes | SHA-256 |
|---|---:|---|
| `indicxlit-encoder.onnx` | 22,509,812 | `aaae25022c366bf2997ed264eb08a0a27230d76ef858dd57cc838e2c25dac69f` |
| `indicxlit-decoder.onnx` | 24,122,571 | `072ea946eff1f9a5f223f00b4cdb90eba18dd079ea44aa823f86cbc83d83d9f8` |
| `indicxlit-vocab.txt` | 5,243 | `313b400545b4b08341ad10c33e2d73baaefb194c18e2d74bcdf00392efcdbea5` |

They are the official checkpoint (`transformer/indicxlit.pt` in `indicxlit-en-indic-v1.0.zip` on the
[v1.0 release](https://github.com/AI4Bharat/IndicXlit/releases/tag/v1.0)), converted at full
precision. Nothing is compressed, so the answers are the official model's.

- `export_onnx.py` rebuilds the three files from the release zip. It checks the zip's and the
  checkpoint's SHA-256 first, and the same torch version gives the same bytes.
- `compare_official.py` runs AI4Bharat's own engine (Python, fairseq) on the test names and writes
  `android/app/src/test/resources/indicxlit/official.json`.
- `IndicXlitTest` (unit tests) runs the app's own search over the ONNX files on the same names and
  requires the same answers, all four candidates of every word.

How the app uses it (`logic/NameSpeller.kt`): the host's own spelling first (this event, then
names and words they corrected in earlier events, from `name_memory.json`), then Amantran's checked
word list (honorifics, relations, common names), then IndicXlit's top answer (beam 4, no
rescoring), remembered per word so each word is worked out once. The spelling rules (`Translit`)
are used only if the model can't run.
