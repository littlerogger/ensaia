"""Builds pre-rendered language pages directly from site/index.html and site/i18n.js:

    site/en/index.html   full English HTML, head tags, JSON-LD, and English OpenGraph card
    site/es/index.html   full Spanish HTML, head tags, JSON-LD, and Spanish OpenGraph card
    site/pt/index.html   Portuguese mirror path for clean social preview cache busting

Also validates that PT, EN, and ES tables in site/i18n.js cover every data-i18n* attribute
in site/index.html with zero missing keys.

    python3 site/make-pages.py
"""
from html import escape
from html.parser import HTMLParser
import json
from pathlib import Path
import re

SITE = Path(__file__).resolve().parent
BASE = (SITE / "index.html").read_text(encoding="utf-8")
I18N_RAW = (SITE / "i18n.js").read_text(encoding="utf-8")

m = re.search(r"window\.I18N\s*=\s*(\{.*\})\s*;", I18N_RAW, re.S)
if not m:
    raise SystemExit("Could not parse strict JSON window.I18N object from site/i18n.js")
I18N = json.loads(m.group(1))

for code in ("pt", "en", "es"):
    if code not in I18N:
        raise SystemExit(f"Missing language '{code}' in site/i18n.js")

# Ensure PT/EN/ES key sets match identically.
pt_keys = set(I18N["pt"].keys())
for code in ("en", "es"):
    keys = set(I18N[code].keys())
    if pt_keys - keys:
        raise SystemExit(f"{code}: missing keys compared to pt: {sorted(pt_keys - keys)}")
    if keys - pt_keys:
        raise SystemExit(f"{code}: extra keys not in pt: {sorted(keys - pt_keys)}")

# Ensure every data-i18n* attribute in index.html exists in all tables.
html_i18n_keys = set(re.findall(r'data-i18n(?:-alt|-aria-label)?="([^"]+)"', BASE))
required_meta_keys = {"title", "meta.desc", "og.title", "og.desc", "og.imageAlt"}
missing = (html_i18n_keys | required_meta_keys) - pt_keys
if missing:
    raise SystemExit(f"Keys referenced in index.html/head missing from site/i18n.js: {sorted(missing)}")

VOID = {"area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "param", "source", "track", "wbr"}


def line_offsets(text: str) -> list[int]:
    starts = [0]
    for idx, ch in enumerate(text):
        if ch == "\n":
            starts.append(idx + 1)
    return starts


def replace_attr(tag_text: str, attr: str, new_val: str) -> str:
    escaped = escape(new_val, quote=True)
    pat = re.compile(rf'(\b{re.escape(attr)}\s*=\s*)"[^"]*"')
    if not pat.search(tag_text):
        raise SystemExit(f"Expected attribute '{attr}' in tag: {tag_text}")
    return pat.sub(lambda match: f'{match.group(1)}"{escaped}"', tag_text, count=1)


class BakeParser(HTMLParser):
    def __init__(self, src: str, lang: str, table: dict[str, str]):
        super().__init__(convert_charrefs=False)
        self.src = src
        self.starts = line_offsets(src)
        self.lang = lang
        self.t = table
        self.stack: list[tuple[str, int, str | None]] = []
        self.edits: list[tuple[int, int, str]] = []

    def off(self, pos: tuple[int, int]) -> int:
        line, col = pos
        return self.starts[line - 1] + col

    def handle_starttag(self, tag: str, attrs_list: list[tuple[str, str | None]]):
        start_idx = self.off(self.getpos())
        raw_tag = self.get_starttag_text()
        end_idx = start_idx + len(raw_tag)
        attrs = dict(attrs_list)

        new_tag = raw_tag
        if "data-i18n-alt" in attrs and attrs["data-i18n-alt"]:
            new_tag = replace_attr(new_tag, "alt", str(self.t[attrs["data-i18n-alt"]]))
        if "data-i18n-aria-label" in attrs and attrs["data-i18n-aria-label"]:
            new_tag = replace_attr(new_tag, "aria-label", str(self.t[attrs["data-i18n-aria-label"]]))
        if tag == "button" and "data-lang" in attrs:
            pressed = "true" if attrs["data-lang"] == self.lang else "false"
            new_tag = replace_attr(new_tag, "aria-pressed", pressed)

        if new_tag != raw_tag:
            self.edits.append((start_idx, end_idx, new_tag))

        if tag not in VOID:
            self.stack.append((tag, end_idx, attrs.get("data-i18n")))

    def handle_endtag(self, tag: str):
        endtag_start = self.off(self.getpos())
        while self.stack:
            top_tag, inner_start, i18n_key = self.stack.pop()
            if top_tag == tag:
                if i18n_key:
                    self.edits.append((inner_start, endtag_start, str(self.t[i18n_key])))
                return
        raise SystemExit(f"Unbalanced HTML end tag </{tag}> while baking {self.lang}")


def apply_edits(src: str, edits: list[tuple[int, int, str]]) -> str:
    ordered = sorted(edits, key=lambda e: (e[0], e[1]))
    for i in range(1, len(ordered)):
        if ordered[i][0] < ordered[i - 1][1]:
            raise SystemExit(f"Overlapping i18n edits detected: {ordered[i - 1]} vs {ordered[i]}")
    out = src
    for start, end, repl in reversed(ordered):
        out = out[:start] + repl + out[end:]
    return out


def build(folder: str, lang: str, html_lang: str, og_img: str, og_url: str, canonical: str):
    t = I18N[lang]
    parser = BakeParser(BASE, lang, t)
    parser.feed(BASE)
    parser.close()
    s = apply_edits(BASE, parser.edits)

    # Head + JSON-LD localization
    s = s.replace('<html lang="pt-BR" data-baked-lang="pt">',
                  f'<html lang="{html_lang}" data-default-lang="{lang}" data-baked-lang="{lang}">', 1)
    s = replace_one(s, "<title>Ensaia · Toque com a banda, sem a sua parte</title>",
                    f"<title>{escape(t['title'])}</title>")
    s = re.sub(r'(<meta name="description" content=")[^"]*(")',
               lambda match: f'{match.group(1)}{escape(t["meta.desc"], quote=True)}{match.group(2)}', s, count=1)
    s = re.sub(r'(<link rel="canonical" href=")[^"]*(")',
               lambda match: f'{match.group(1)}{canonical}{match.group(2)}', s, count=1)
    s = re.sub(r'(<meta property="og:title" content=")[^"]*(")',
               lambda match: f'{match.group(1)}{escape(t["og.title"], quote=True)}{match.group(2)}', s, count=1)
    s = re.sub(r'(<meta property="og:description" content=")[^"]*(")',
               lambda match: f'{match.group(1)}{escape(t["og.desc"], quote=True)}{match.group(2)}', s, count=1)
    s = re.sub(r'(<meta property="og:image" content=")[^"]*(")',
               lambda match: f'{match.group(1)}{og_img}{match.group(2)}', s, count=1)
    s = re.sub(r'(<meta property="og:image:alt" content=")[^"]*(")',
               lambda match: f'{match.group(1)}{escape(t["og.imageAlt"], quote=True)}{match.group(2)}', s, count=1)
    s = re.sub(r'(<meta property="og:url" content=")[^"]*(")',
               lambda match: f'{match.group(1)}{og_url}{match.group(2)}', s, count=1)
    s = re.sub(r'(<meta name="twitter:image" content=")[^"]*(")',
               lambda match: f'{match.group(1)}{og_img}{match.group(2)}', s, count=1)

    def update_ld(match: re.Match) -> str:
        data = json.loads(match.group(1))
        data["inLanguage"] = html_lang
        data["url"] = og_url if lang != "pt" else "https://ensaia.vercel.app/"
        data["description"] = t["meta.desc"]
        return '<script type="application/ld+json">\n' + json.dumps(data, ensure_ascii=False, indent=2) + "\n</script>"

    s = re.sub(r'<script type="application/ld\+json">\s*(\{.*?\})\s*</script>', update_ld, s, count=1, flags=re.S)

    # Files live one folder up.
    for attr in ('href="style.css', 'src="i18n.js', 'src="demo.js', 'src="stretch.js', 'src="feedback.js', 'src="separate.js', 'src="app.js', 'href="img/', 'src="img/', 'poster="img/'):
        s = s.replace(attr, attr.replace('"', '"../', 1))

    (SITE / folder).mkdir(exist_ok=True)
    (SITE / folder / "index.html").write_text(s, encoding="utf-8", newline="")
    print(f"site/{folder}/index.html ({len(parser.edits)} baked items)")


def replace_one(text: str, old: str, new: str) -> str:
    if old not in text:
        raise SystemExit(f"Expected snippet not found in index.html: {old[:70]}")
    return text.replace(old, new, 1)


build("en", "en", "en", "https://ensaia.vercel.app/img/og-2-en.jpg", "https://ensaia.vercel.app/en", "https://ensaia.vercel.app/en")
build("es", "es", "es", "https://ensaia.vercel.app/img/og-2-es.jpg", "https://ensaia.vercel.app/es", "https://ensaia.vercel.app/es")
build("pt", "pt", "pt-BR", "https://ensaia.vercel.app/img/og-2.jpg", "https://ensaia.vercel.app/pt", "https://ensaia.vercel.app/")
