"""Checks Amantran's message translation on a running emulator or phone (debug build installed).

    python scripts/translation_check.py              all checks
    python scripts/translation_check.py --raw        also show what the bare translator gives

Every message in translation_corpus.json (plus the ready-made messages) is translated into the
other two languages through the app's real pipeline, then back again (round trip). Each result is
checked automatically; the full results go to translation_report.json for reading by a person.
"""
import json
import os
import re
import subprocess
import sys
import time

sys.stdout.reconfigure(encoding="utf-8")
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
ADB = os.environ.get("ADB", "D:/Android/Sdk/platform-tools/adb.exe")
LANGS = ["en", "hi", "gu"]

TAG = re.compile(r"\{[a-z_][a-z0-9_]*\}")
DEVA = re.compile(r"[\u0900-\u097F]")
GUJ = re.compile(r"[\u0A80-\u0AFF]")
LATIN_WORD = re.compile(r"[A-Za-z]{2,}")
EMOJI = re.compile(r"[\U0001F300-\U0001FAFF\u2600-\u27BF\u2764]")
FORMAT = {"*": re.compile(r"(?<![\w*])\*(?![\s*])[^\n*]*?[^\s*]\*(?![\w])"),
          "_": re.compile(r"(?<![\w_])_(?![\s_])[^\n_]*?[^\s_]_(?![\w])"),
          "~": re.compile(r"(?<![\w~])~(?![\s~])[^\n~]*?[^\s~]~(?![\w])")}
# Brand and place names, abbreviations and units that may stay in English letters.
LATIN_OK = {"whatsapp", "rsvp", "am", "pm", "ok", "dj", "pin", "flat", "hotel"}


def adb(*a):
    return subprocess.run([ADB, *a], capture_output=True).stdout.decode("utf-8", "replace")


def templates():
    """The ready-made messages, read from Templates.kt."""
    src = open(os.path.join(ROOT, "android/app/src/main/java/com/amantran/app/logic/Templates.kt"), encoding="utf-8").read()
    blocks = {"detailed": src.split("val DEFAULTS")[1].split("val SIMPLE")[0],
              "simple": src.split("val SIMPLE")[1].split("val SAMPLE_NAME")[0]}
    out = []
    pattern = re.compile(r'Lang\.(EN|HI|GU) to (?:listOf\((.*?)\)\.joinToString|"((?:[^"\\]|\\.)*)")', re.S)
    for kind, block in blocks.items():
        for m in pattern.finditer(block):
            if m.group(2) is not None:
                text = "\n".join(json.loads(q) for q in re.findall(r'"(?:[^"\\]|\\.)*"', m.group(2)))
            else:
                text = json.loads('"' + m.group(3) + '"')
            out.append({"id": "template-%s-%s" % (kind, m.group(1).lower()), "lang": m.group(1).lower(), "text": text})
    return out


def run(cases):
    path = os.path.join(HERE, ".tr_in.json")
    json.dump({"cases": cases}, open(path, "w", encoding="utf-8"), ensure_ascii=False)
    adb("push", path, "/data/local/tmp/tr_in.json")
    adb("shell", "chmod 644 /data/local/tmp/tr_in.json")
    adb("shell", "run-as com.amantran.app rm -f files/tr_done")
    adb("shell", "am broadcast -n com.amantran.app/.debug.TranslateCheck")
    for _ in range(900):
        time.sleep(2)
        if adb("shell", "run-as com.amantran.app cat files/tr_done").strip().isdigit():
            break
    os.remove(path)
    return json.loads(adb("shell", "run-as com.amantran.app cat files/tr_out.json"))


def numbers(s):
    s = s.translate(str.maketrans("०१२३४५६७८९૦૧૨૩૪૫૬૭૮૯", "01234567890123456789"))
    return sorted(re.findall(r"\d+", TAG.sub(" ", s)))


def problems(src, out, to):
    """Everything wrong with one translation that a program can tell."""
    p = []
    if out.startswith(("REFUSED", "ERROR")):
        return [out]
    if sorted(TAG.findall(src)) != sorted(TAG.findall(out)):
        p.append("tags changed: %s -> %s" % (TAG.findall(src), TAG.findall(out)))
    if src.count("\n") != out.count("\n"):
        p.append("line breaks changed")
    elif [l.strip() == "" for l in src.split("\n")] != [l.strip() == "" for l in out.split("\n")]:
        p.append("blank lines moved")
    for mark, rx in FORMAT.items():
        if len(rx.findall(src)) != len(rx.findall(out)):
            p.append("%s formatting lost" % mark)
    if sorted(EMOJI.findall(src)) != sorted(EMOJI.findall(out)):
        p.append("emoji changed")
    if numbers(src) != numbers(out):
        p.append("numbers changed: %s -> %s" % (numbers(src), numbers(out)))
    bare = TAG.sub(" ", out)
    if to == "en" and (DEVA.search(bare) or GUJ.search(bare)):
        p.append("Hindi/Gujarati letters left: " + " ".join(re.findall(r"[\u0900-\u097F\u0A80-\u0AFF]+", bare))[:60])
    if to == "hi" and GUJ.search(bare):
        p.append("Gujarati letters left")
    if to == "gu" and DEVA.search(bare.replace("॥", "")):
        p.append("Hindi letters left: " + " ".join(re.findall(r"[\u0900-\u097F]+", bare))[:60])
    if to != "en":
        left = [w for w in LATIN_WORD.findall(bare) if w.lower() not in LATIN_OK]
        src_latin = set(w.lower() for w in LATIN_WORD.findall(TAG.sub(" ", src)))
        left = [w for w in left if w.lower() not in src_latin or w[0].islower()]
        if left:
            p.append("English letters left: " + " ".join(left)[:60])
    # A letter glued to a tag that had a space (or nothing) before in the original.
    for m in re.finditer(r"(\{[a-z_]+\})([^\W\d_]+)", out):
        if not re.search(re.escape(m.group(1)) + r"[^\W\d_]", src):
            p.append("letters glued to %s: %s" % (m.group(1), m.group(0)))
    return p


def main():
    corpus = json.load(open(os.path.join(HERE, "translation_corpus.json"), encoding="utf-8"))
    messages = templates() + corpus["messages"]
    raw = "--raw" in sys.argv
    cases = []
    for m in messages:
        for to in LANGS:
            if to != m["lang"]:
                cases.append({"id": f"{m['id']}>{to}", "from": m["lang"], "to": to, "mode": "message", "text": m["text"]})
                if raw:
                    cases.append({"id": f"{m['id']}>{to}:raw", "from": m["lang"], "to": to, "mode": "raw", "text": m["text"]})
    for name in corpus["names"]:
        for to in ("hi", "gu"):
            cases.append({"id": f"name:{name}>{to}", "from": "en", "to": to, "mode": "name", "text": name})
            cases.append({"id": f"name:{name}>{to}:raw", "from": "en", "to": to, "mode": "raw", "text": name})
    print("translating %d cases..." % len(cases))
    first = run(cases)
    # Round trips: each translation back into the message's own language.
    back = [{"id": r["id"] + ">back", "from": r["to"], "to": r["from"], "mode": "message", "text": r["out"]}
            for r in first if r.get("id", "").count(">") == 1 and ":" not in r["id"] and not r["out"].startswith(("REFUSED", "ERROR"))]
    print("round trips: %d cases..." % len(back))
    second = run(back)

    report = []
    bad = 0
    for r in first + second:
        rid = r.get("id", "")
        if rid.startswith("name:"):
            continue
        if rid.endswith(":raw"):
            report.append(r)
            continue
        found = problems(r["in"], r["out"], r["to"])
        r["problems"] = found
        report.append(r)
        if found:
            bad += 1
            print("FAIL %-32s %s" % (rid, "; ".join(found)))
    checked = len([r for r in report if "problems" in r])
    print("\n%d of %d translations pass every automatic check" % (checked - bad, checked))
    names = {r["id"]: r["out"] for r in first if r.get("id", "").startswith("name:")}
    json.dump({"translations": report, "names": names}, open(os.path.join(HERE, "translation_report.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    print("full results: scripts/translation_report.json")
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main())
