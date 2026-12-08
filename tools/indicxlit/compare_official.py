#!/usr/bin/env python3
"""Writes what AI4Bharat's own IndicXlit engine gives for the test names, so the app's search over
the ONNX files can be checked against it (IndicXlitTest compares them, word for word).

    pip install "pip<24.1" torch==1.13.1 torchaudio==0.13.1 "numpy<1.24" fairseq==0.12.2 \
        ai4bharat-transliteration==1.1.3          (Python 3.9 on Linux; fairseq won't build on Windows)
    python tools/indicxlit/compare_official.py

Settings are the engine's defaults except rescoring, which the app doesn't use: beam 4, top 4 per
word (translit_word) and the top answer per word for full names (translit_sentence). Reads the
names from android/app/src/test/resources/indicxlit/ and writes official.json there.
"""
import json
import os

from ai4bharat.transliteration import XlitEngine

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, "..", "..", "android", "app", "src", "test", "resources", "indicxlit")

words, seen = [], set()
for line in open(os.path.join(RES, "reference.tsv"), encoding="utf-8"):
    if line.strip() and not line.startswith("#"):
        w = line.split("\t")[1]
        if w.lower() not in seen:
            seen.add(w.lower())
            words.append(w)
full = [l.strip() for l in open(os.path.join(RES, "fullnames.txt"), encoding="utf-8") if l.strip()]

e = XlitEngine(["gu", "hi"], beam_width=4, rescore=False)
out = {"words": {}, "full": {}}
for lang in ("gu", "hi"):
    out["words"][lang] = {w: e.translit_word(w, lang_code=lang, topk=4) for w in words}
    out["full"][lang] = {n: e.translit_sentence(n, lang_code=lang) for n in full}
json.dump(out, open(os.path.join(RES, "official.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=1)
print(len(words), "words and", len(full), "full names in each language")
