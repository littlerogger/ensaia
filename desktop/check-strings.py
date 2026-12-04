"""Checks the app's translations: every text passed to tr("...") or tk("...") must be in the
English and Spanish tables of Strings.kt, with the same %s / %d placeholders.

    python desktop/check-strings.py            checks the Windows app
    python desktop/check-strings.py android    checks the Android app

Lists missing or unused texts (exit code 1 if any is missing).
"""
import re
import sys
from pathlib import Path

sys.stdout.reconfigure(encoding="utf-8")

ROOT = Path(__file__).resolve().parent.parent
if sys.argv[1:] == ["android"]:
    SRC = ROOT / "android" / "app" / "src" / "main" / "java" / "app" / "stemlab"
else:
    SRC = ROOT / "desktop" / "src" / "main" / "kotlin" / "app" / "stemlab"
LIT = r'"((?:[^"\\]|\\.)*)"'

used: dict[str, str] = {}
for f in sorted(SRC.glob("*.kt")):
    for m in re.finditer(r"\bt[rk]\(" + LIT, f.read_text(encoding="utf-8")):
        used.setdefault(m.group(1), f.name)

strings = (SRC / "Strings.kt").read_text(encoding="utf-8")
ok = True
for table in ("EN", "ES"):
    body = re.search(r"\nprivate val " + table + r" = mapOf\((.*?)\n\)", strings, re.S)
    pairs = dict(re.findall(LIT + r"\s+to\s+" + LIT, body.group(1))) if body else {}
    for key, where in used.items():
        if key not in pairs:
            print(f"{table}: falta ({where}): {key}")
            ok = False
        elif sorted(re.findall(r"%(?:\.\d)?[sdf%]", key)) != sorted(re.findall(r"%(?:\.\d)?[sdf%]", pairs[key])):
            print(f"{table}: marcadores diferentes: {key}")
            ok = False
    for key in pairs:
        if key not in used:
            print(f"{table}: sem uso: {key}")

print(f"{len(used)} textos" + (" - tudo traduzido" if ok else ""))
sys.exit(0 if ok else 1)
