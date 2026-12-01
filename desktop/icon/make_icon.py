"""Draws the Ensaia icon and writes icon.png (1024), icon.ico (Windows) and tray.png.

    python make_icon.py <A|B|C> <output folder>
"""
import math
import sys
from pathlib import Path

from PIL import Image, ImageDraw

BG = (19, 21, 25, 255)
GROOVE = (42, 45, 49, 255)
WHITE = (255, 255, 255, 255)
CYAN = (0, 216, 232, 255)
STEMS = [(237, 147, 177, 255), (239, 159, 39, 255), (133, 183, 235, 255), (93, 202, 165, 255)]


def draw(style: str, size: int = 1024) -> Image.Image:
    s = size * 4  # supersample
    k = s / 160
    im = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.rounded_rectangle((0, 0, s - 1, s - 1), radius=int(36 * k), fill=BG)

    def rr(x, y, w, h, r, fill):
        d.rounded_rectangle((x * k, y * k, (x + w) * k, (y + h) * k), radius=r * k, fill=fill)

    if style == "A":
        levels = [70, 55, 85, 62]
        for i, (lv, c) in enumerate(zip(levels, STEMS)):
            x = 28 + i * 28
            rr(x, 40, 16, 92, 8, GROOVE)
            rr(x, lv, 16, 132 - lv, 8, c)
            rr(x - 6, lv - 6, 28, 12, 6, WHITE)
    elif style == "B":
        for i, c in enumerate(STEMS):
            y0 = 58 + i * 24
            pts = [((20 + t) * k, (y0 - 14 * math.sin((t / 40) * math.pi)) * k) for t in range(0, 121, 2)]
            d.line(pts, fill=c, width=int(9 * k), joint="curve")
            for p in (pts[0], pts[-1]):
                r = 4.5 * k
                d.ellipse((p[0] - r, p[1] - r, p[0] + r, p[1] + r), fill=c)
    else:  # C
        def bez(p0, p1, p2, p3, n=40):
            return [(((1 - t) ** 3 * p0[0] + 3 * (1 - t) ** 2 * t * p1[0] + 3 * (1 - t) * t * t * p2[0] + t ** 3 * p3[0]) * k,
                     ((1 - t) ** 3 * p0[1] + 3 * (1 - t) ** 2 * t * p1[1] + 3 * (1 - t) * t * t * p2[1] + t ** 3 * p3[1]) * k)
                    for t in [i / n for i in range(n + 1)]]
        pts = bez((112, 46), (100, 34), (52, 34), (50, 60)) + bez((50, 60), (48, 84), (110, 76), (110, 102)) + \
            bez((110, 102), (110, 128), (60, 128), (46, 114))
        d.line(pts, fill=CYAN, width=int(16 * k), joint="curve")
        for p in (pts[0], pts[-1]):
            r = 8 * k
            d.ellipse((p[0] - r, p[1] - r, p[0] + r, p[1] + r), fill=CYAN)
        rr(124, 70, 6, 20, 3, CYAN); rr(134, 62, 6, 36, 3, CYAN); rr(24, 76, 6, 12, 3, CYAN)
    return im.resize((size, size), Image.LANCZOS)


def main(style: str, out: Path) -> None:
    out.mkdir(parents=True, exist_ok=True)
    big = draw(style, 1024)
    big.save(out / "icon.png")
    big.save(out / "icon.ico", sizes=[(16, 16), (24, 24), (32, 32), (48, 48), (64, 64), (128, 128), (256, 256)])
    big.resize((64, 64), Image.LANCZOS).save(out / "tray.png")


if __name__ == "__main__":
    main(sys.argv[1].upper(), Path(sys.argv[2]))
