"""Feature graphic 1024x500: the app icon blended into a navy scanner background, title, Botysław mascot.
Usage: python compose_feature_graphic.py <icon-512.png> <old feature graphic with mascot> <out.png>"""
import math, random, sys
from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

icon_p, old_p, out = sys.argv[1:4]
W, H = 1024, 500
NAVY = (1, 18, 53)          # the icon's own background colour
MINT, GOLD = (52, 230, 170), (255, 196, 64)

def radial(cx, cy, r, color, alpha):
    m = Image.new('L', (W, H))
    d = ImageDraw.Draw(m)
    for i in range(40, 0, -1):
        rr = r * i / 40
        d.ellipse([cx - rr, cy - rr * .8, cx + rr, cy + rr * .8], fill=int(alpha * (1 - i / 40) ** 1.6))
    return Image.new('RGB', (W, H), color), m.filter(ImageFilter.GaussianBlur(12))

# Background: icon navy on the left, deeper blue-violet to the right.
bg = Image.new('RGB', (W, H))
d = ImageDraw.Draw(bg)
for x in range(W):
    t = x / (W - 1)
    d.line([(x, 0), (x, H)], fill=tuple(int(a + (b - a) * t) for a, b in zip(NAVY, (14, 12, 44))))
img = bg
for c, m in [radial(200, 250, 330, MINT, 70), radial(880, 250, 300, (140, 110, 255), 60), radial(560, 520, 260, GOLD, 26)]:
    img.paste(c, (0, 0), m)

# Scanner grid, faded towards the edges and away from the icon.
grid = Image.new('L', (W, H))
gd = ImageDraw.Draw(grid)
for x in range(0, W, 32): gd.line([(x, 0), (x, H)], fill=26)
for y in range(10, H, 32): gd.line([(0, y), (W, y)], fill=26)
fade = Image.new('L', (W, H))
fd = ImageDraw.Draw(fade)
for i in range(60):
    fd.ellipse([W * .5 - 600 + i * 6, H * .5 - 330 + i * 3, W * .5 + 600 - i * 6, H * .5 + 330 - i * 3], fill=min(255, i * 6))
hole = Image.new('L', (W, H), 255)
ImageDraw.Draw(hole).ellipse([40, 90, 360, 410], fill=0)
grid = ImageChops.multiply(ImageChops.multiply(grid, fade), hole.filter(ImageFilter.GaussianBlur(40)))
img.paste(Image.new('RGB', (W, H), (120, 200, 255)), (0, 0), grid)

# Diagonal light streaks.
streak = Image.new('L', (W, H))
sd = ImageDraw.Draw(streak)
for x0, w, a in [(300, 60, 18), (420, 18, 22), (690, 40, 14)]:
    sd.polygon([(x0, 0), (x0 + w, 0), (x0 + w - 220, H), (x0 - 220, H)], fill=a)
img.paste(Image.new('RGB', (W, H), (200, 230, 255)), (0, 0), streak.filter(ImageFilter.GaussianBlur(14)))

# Icon: its flat navy background is keyed out, so the hammer and scanner frame float on the scene.
def key_out(im, key, lo, hi):
    px = im.load()
    out = Image.new('RGBA', im.size)
    op = out.load()
    for y in range(im.height):
        for x in range(im.width):
            r, g, b = px[x, y][:3]
            dist = math.sqrt((r - key[0]) ** 2 + (g - key[1]) ** 2 + (b - key[2]) ** 2)
            a = max(0.0, min(1.0, (dist - lo) / (hi - lo)))
            if a <= 0: continue
            op[x, y] = tuple(max(0, min(255, int((v - k * (1 - a)) / a))) for v, k in zip((r, g, b), key)) + (int(a * 255),)
    return out
icon = key_out(Image.open(icon_p).convert('RGB').resize((340, 340), Image.LANCZOS), NAVY, 6, 46)
img.paste(icon, (30, 80), icon)

# Sparkles.
def sparkle(cx, cy, r, color, a=255):
    s = Image.new('L', (W, H))
    sd = ImageDraw.Draw(s)
    sd.polygon([(cx, cy - r), (cx + r * .18, cy - r * .18), (cx + r, cy), (cx + r * .18, cy + r * .18),
                (cx, cy + r), (cx - r * .18, cy + r * .18), (cx - r, cy), (cx - r * .18, cy - r * .18)], fill=a)
    glow = s.filter(ImageFilter.GaussianBlur(r * .5)).point(lambda v: v * .8)
    img.paste(Image.new('RGB', (W, H), color), (0, 0), glow)
    img.paste(Image.new('RGB', (W, H), (255, 255, 245)), (0, 0), s)
random.seed(7)
for cx, cy, r, c in [(392, 86, 11, GOLD), (700, 70, 8, MINT), (745, 430, 10, GOLD), (990, 60, 9, MINT),
                     (612, 420, 6, MINT), (420, 440, 7, (180, 160, 255)), (960, 440, 7, GOLD), (365, 300, 5, MINT)]:
    sparkle(cx, cy, r, c)

# Mascot: keyed out of the old graphic's flat background (16, 24, 39) and un-premultiplied.
m = key_out(Image.open(old_p).convert('RGB').crop((765, 100, 1000, 412)), (16, 24, 39), 6, 46)
shadow = Image.new('L', (W, H))
ImageDraw.Draw(shadow).ellipse([790, 395, 950, 420], fill=110)
img.paste((0, 0, 10), (0, 0), shadow.filter(ImageFilter.GaussianBlur(8)))
img.paste(m, (765, 96), m)

# Title.
F = 'C:/Windows/Fonts/'
t = Image.new('RGBA', (W, H))
td = ImageDraw.Draw(t)
td.text((392, 140), 'Botysław', font=ImageFont.truetype(F + 'seguibl.ttf', 76), fill=(255, 255, 255, 255))
td.text((392, 222), 'Skaner', font=ImageFont.truetype(F + 'seguibl.ttf', 76), fill=GOLD + (255,))
td.text((395, 318), 'Zasoby i walki pod kontrolą', font=ImageFont.truetype(F + 'segoeuisl.ttf', 30), fill=(190, 230, 215, 255))
td.rounded_rectangle([395, 370, 640, 376], 3, fill=MINT + (255,))
sh = t.split()[3].filter(ImageFilter.GaussianBlur(9)).point(lambda v: int(v * .65))
img.paste((0, 0, 0), (0, 0), sh)
img.paste(t, (0, 0), t)
img.convert('RGB').save(out, optimize=True)
print(out, img.size, img.mode)
