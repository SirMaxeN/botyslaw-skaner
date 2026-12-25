"""Vertical thumbnails for the tutorial Short: 1080x1920, and a 16:9 one whose centre 9:16 crop shows the same thing.
Usage: python compose_thumbnail_vertical.py <background.png> <out-vertical.png> <out-16x9.png>"""
import sys
from PIL import Image, ImageDraw, ImageFilter, ImageFont

src, out_v, out_h = sys.argv[1:4]
BG = (1, 13, 31)
F = 'C:/Windows/Fonts/'
black = lambda s: ImageFont.truetype(F + 'seguibl.ttf', s)
bold = lambda s: ImageFont.truetype(F + 'segoeuib.ttf', s)
bg = Image.open(src).convert('RGB')
mascot = bg.crop((900, 0, 1664, 936))  # the mascot with its glow, on the flat navy


def fade_edges(im, left, right, top, bottom):
    """Fade the crop's edges into BG so the paste leaves no seam."""
    w, h = im.size
    mask = Image.new('L', (w, h), 255)
    d = ImageDraw.Draw(mask)
    for i in range(max(left, right, top, bottom)):
        if i < left: d.line([(i, 0), (i, h)], fill=int(255 * i / left))
        if i < right: d.line([(w - 1 - i, 0), (w - 1 - i, h)], fill=int(255 * i / right))
    m2 = Image.new('L', (w, h), 255)
    d2 = ImageDraw.Draw(m2)
    for i in range(max(top, bottom)):
        if i < top: d2.line([(0, i), (w, i)], fill=int(255 * i / top))
        if i < bottom: d2.line([(0, h - 1 - i), (w, h - 1 - i)], fill=int(255 * i / bottom))
    from PIL import ImageChops
    return ImageChops.multiply(mask, m2)


def title(img, cx, y, sizes, centered=True):
    layer = Image.new('RGBA', img.size)
    d = ImageDraw.Draw(layer)
    def line(text, font, fill, stroke):
        nonlocal y
        w = d.textlength(text, font=font)
        d.text((cx - w / 2, y), text, font=font, fill=fill, stroke_width=stroke, stroke_fill=(5, 10, 20, 255))
        y += font.size * 1.08
    badge = bold(sizes[0])
    label = 'PORADNIK'
    bw = d.textlength(label, font=badge) + sizes[0] * 1.2
    d.rounded_rectangle([cx - bw / 2, y, cx + bw / 2, y + sizes[0] * 1.6], radius=sizes[0] * .8, fill=(30, 185, 120, 255))
    d.text((cx - d.textlength(label, font=badge) / 2, y + sizes[0] * .1), label, font=badge, fill=(5, 20, 14, 255))
    y += sizes[0] * 2.3
    line('Botysław', black(sizes[1]), (255, 255, 255, 255), max(4, sizes[1] // 18))
    line('Skaner', black(sizes[1]), (255, 196, 64, 255), max(4, sizes[1] // 18))
    y += sizes[2] * .25
    line('krok po kroku', black(sizes[2]), (255, 255, 255, 255), max(3, sizes[2] // 18))
    line('od parowania do wysyłki', bold(sizes[3]), (170, 235, 205, 255), 3)
    shadow = layer.split()[3].filter(ImageFilter.GaussianBlur(10)).point(lambda v: int(v * .7))
    glow = Image.new('RGBA', img.size, (0, 0, 0, 0))
    glow.putalpha(shadow)
    return Image.alpha_composite(Image.alpha_composite(img, glow), layer)


# Vertical 1080x1920: title on top, the mascot large below.
W, H = 1080, 1920
img = Image.new('RGB', (W, H), BG)
m = mascot.resize((980, round(936 * 980 / 764)), Image.LANCZOS)
img.paste(m, ((W - m.width) // 2, H - m.height + 30), fade_edges(m, 40, 40, 220, 1))
img = title(img.convert('RGBA'), W / 2, 110, (44, 170, 92, 48))
img.convert('RGB').save(out_v, optimize=True)
print(out_v, img.size)

# 16:9 1280x720 whose centre 405 px column (what a 9:16 player shows) holds title and mascot.
W, H = 1280, 720
img = Image.new('RGB', (W, H), BG)
m = mascot.resize((round(764 * 450 / 936), 450), Image.LANCZOS)
img.paste(m, ((W - m.width) // 2, H - m.height + 10), fade_edges(m, 60, 60, 120, 1))
img = title(img.convert('RGBA'), W / 2, 28, (20, 64, 34, 20))
img.convert('RGB').save(out_h, optimize=True)
print(out_h, img.size)
