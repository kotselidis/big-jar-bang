"""Writes down how the narrator pronounces her lines: src/main/resources/story/speech.txt.

Run it again after a change in lines.txt:
  uv venv -p 3.12 v && uv pip install -p v/bin/python 'misaki[en]' 'torch<2.9' pip && v/bin/python -m spacy download en_core_web_sm
  v/bin/python scripts/speak.py
and then scripts/voice.sh, which makes the sound.
"""
import re, zlib
from pathlib import Path
from misaki import en

STORY = Path(__file__).parent.parent / "src/main/resources/story"
SPELLED = {"C1": "C one", "C2": "C two", "G1": "G one", "TornadoVM": "Tornado V M", "JVM": "J V M", "bytecode": "byte code", "deoptimization": "D optimization"}
NUMBERS = ("zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen "
           "twenty thirty forty fifty sixty seventy eighty ninety hundred thousand point").split()

g2p = en.G2P(trf=False, british=False, fallback=None)


def sound(text):
    said, tokens = g2p(text)
    missing = [t.text for t in tokens if not t.phonemes and t.text.strip()]
    assert not missing and "❓" not in said, (text, missing)
    return said.strip()


out = ["# id | checksum of the text | how it sounds, one breath after the other; # is a number"]
for line in (STORY / "lines.txt").read_text().splitlines():
    if not line or line.startswith("#"):
        continue
    key, text = line.split("|")
    spoken = re.sub("|".join(SPELLED), lambda m: SPELLED[m.group()], text)
    said, breath = [], ""
    for sentence in re.split(r"(?<=[.!?]) ", spoken):
        s = " # ".join(sound(part) for part in sentence.split("{n}")) if "{n}" in sentence else sound(sentence)
        if breath and len(breath) + len(s) > 190:
            said.append(breath)
            breath = ""
        breath = (breath + " " + s).strip()
    said.append(breath)
    out.append(f"{key}|{zlib.crc32(text.encode()):08x}|{'¦'.join(said)}")
for word in NUMBERS:
    out.append(f"={word}|0|{sound(word)}")
(STORY / "speech.txt").write_text("\n".join(out) + "\n")
print(len(out) - 1, "lines")
