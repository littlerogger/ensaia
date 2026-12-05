"""Builds site/en/index.html from site/index.html: the same page, opening in English, with English link
previews (title, description and card image) for posts in English.

    python site/make-en.py      run it again after changing index.html
"""
from pathlib import Path

SITE = Path(__file__).resolve().parent
s = (SITE / "index.html").read_text(encoding="utf-8")


def sub(old, new):
    global s
    if old not in s:
        raise SystemExit(f"not found in index.html: {old[:70]}")
    s = s.replace(old, new)


# Language: the page opens in English (app.js reads data-default-lang).
sub('<html lang="pt-BR">', '<html lang="en" data-default-lang="en">')
sub("<title>Ensaia · Toque com a banda, sem a sua parte</title>", "<title>Ensaia · Play with the band, without your part</title>")
sub('<meta name="description" content="App grátis que separa qualquer música em faixas e abre cada uma sem o seu instrumento. Metrônomo que segue a música, velocidade e tom. Android e Windows, sem conta.">',
    '<meta name="description" content="Free app that splits any song into tracks and opens each one without your instrument. A metronome that follows the song, speed and key. Android and Windows, no account.">')
# Link preview in English
sub('<meta property="og:title" content="Ensaia · Toque com a banda, sem a sua parte">', '<meta property="og:title" content="Ensaia · Play with the band, without your part">')
sub('<meta property="og:description" content="Separa qualquer música em faixas e abre cada uma sem o seu instrumento. Grátis, sem conta, Android e Windows.">',
    '<meta property="og:description" content="Splits any song into tracks and opens each one without your instrument. Free, no account, Android and Windows.">')
s = s.replace("https://ensaia.vercel.app/img/og-2.jpg", "https://ensaia.vercel.app/img/og-2-en.jpg")
sub('<meta property="og:image:alt" content="Ensaia: a música inteira entra, sai separada em voz, bateria, baixo, guitarra e teclado, e o seu instrumento fica de fora para você tocar.">',
    '<meta property="og:image:alt" content="Ensaia: the whole song goes in and comes out split into vocals, drums, bass, guitar and keys, with your instrument left out for you to play.">')
sub('<meta property="og:url" content="https://ensaia.vercel.app/">', '<meta property="og:url" content="https://ensaia.vercel.app/en">')
# Files live one folder up.
for attr in ('href="style.css', 'src="i18n.js', 'src="demo.js', 'src="app.js', 'href="img/', 'src="img/', 'poster="img/'):
    s = s.replace(attr, attr.replace('"', '"../', 1))

(SITE / "en").mkdir(exist_ok=True)
(SITE / "en" / "index.html").write_text(s, encoding="utf-8", newline="")
print("site/en/index.html")
