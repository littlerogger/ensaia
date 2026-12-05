"""Builds the language pages from site/index.html:

    site/en/index.html   opens in English, with English link previews (title, description, card)
    site/pt/index.html   opens in Portuguese; a second address for sharing in Portuguese

The X caches a link's card for days; a fresh address (like /pt) shows a new card right away.

    python site/make-pages.py      run it again after changing index.html
"""
from pathlib import Path

SITE = Path(__file__).resolve().parent
BASE = (SITE / "index.html").read_text(encoding="utf-8")


def build(folder, edits):
    s = BASE
    for old, new in edits:
        if old not in s:
            raise SystemExit(f"not found in index.html: {old[:70]}")
        s = s.replace(old, new)
    # Files live one folder up.
    for attr in ('href="style.css', 'src="i18n.js', 'src="demo.js', 'src="app.js', 'href="img/', 'src="img/', 'poster="img/'):
        s = s.replace(attr, attr.replace('"', '"../', 1))
    (SITE / folder).mkdir(exist_ok=True)
    (SITE / folder / "index.html").write_text(s, encoding="utf-8", newline="")
    print(f"site/{folder}/index.html")


build("en", [
    ('<html lang="pt-BR">', '<html lang="en" data-default-lang="en">'),
    ("<title>Ensaia · Toque com a banda, sem a sua parte</title>", "<title>Ensaia · Play with the band, without your part</title>"),
    ('<meta name="description" content="App grátis que separa qualquer música em faixas e abre cada uma sem o seu instrumento. Metrônomo que segue a música, velocidade e tom. Android e Windows, sem conta.">',
     '<meta name="description" content="Free app that splits any song into tracks and opens each one without your instrument. A metronome that follows the song, speed and key. Android and Windows, no account.">'),
    ('<meta property="og:title" content="Ensaia · Toque com a banda, sem a sua parte">', '<meta property="og:title" content="Ensaia · Play with the band, without your part">'),
    ('<meta property="og:description" content="Separa qualquer música em faixas e abre cada uma sem o seu instrumento. Grátis, sem conta, Android e Windows.">',
     '<meta property="og:description" content="Splits any song into tracks and opens each one without your instrument. Free, no account, Android and Windows.">'),
    ('<meta property="og:image" content="https://ensaia.vercel.app/img/og-2.jpg">', '<meta property="og:image" content="https://ensaia.vercel.app/img/og-2-en.jpg">'),
    ('<meta name="twitter:image" content="https://ensaia.vercel.app/img/og-2.jpg">', '<meta name="twitter:image" content="https://ensaia.vercel.app/img/og-2-en.jpg">'),
    ('<meta property="og:image:alt" content="Ensaia: a música inteira entra, sai separada em voz, bateria, baixo, guitarra e teclado, e o seu instrumento fica de fora para você tocar.">',
     '<meta property="og:image:alt" content="Ensaia: the whole song goes in and comes out split into vocals, drums, bass, guitar and keys, with your instrument left out for you to play.">'),
    ('<meta property="og:url" content="https://ensaia.vercel.app/">', '<meta property="og:url" content="https://ensaia.vercel.app/en">'),
])

build("pt", [
    ('<html lang="pt-BR">', '<html lang="pt-BR" data-default-lang="pt">'),
    ('<meta property="og:url" content="https://ensaia.vercel.app/">', '<meta property="og:url" content="https://ensaia.vercel.app/pt">'),
])
