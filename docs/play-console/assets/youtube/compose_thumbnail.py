"""Compose the YouTube thumbnail: Codex background + Polish title in Segoe UI."""
import sys
from PIL import Image, ImageDraw, ImageFilter, ImageFont

src, out = sys.argv[1], sys.argv[2]
W, H = 1280, 720
bg = Image.open(src).convert("RGB")
# Cover-crop to 16:9.
scale = max(W / bg.width, H / bg.height)
bg = bg.resize((round(bg.width * scale), round(bg.height * scale)), Image.LANCZOS)
left, top = (bg.width - W) // 2, (bg.height - H) // 2
img = bg.crop((left, top, left + W, top + H)).convert("RGBA")

# Darken the left side a little so the title reads well.
shade = Image.new("RGBA", (W, H))
sd = ImageDraw.Draw(shade)
for x in range(W):
    a = int(170 * max(0.0, 1 - x / (W * 0.62)))
    sd.line([(x, 0), (x, H)], fill=(6, 12, 24, a))
img = Image.alpha_composite(img, shade)

F = "C:/Windows/Fonts/"
black = lambda s: ImageFont.truetype(F + "seguibl.ttf", s)
bold = lambda s: ImageFont.truetype(F + "segoeuib.ttf", s)

text = Image.new("RGBA", (W, H))
d = ImageDraw.Draw(text)
X = 64

def outlined(xy, s, font, fill, stroke=7):
    d.text(xy, s, font=font, fill=fill, stroke_width=stroke, stroke_fill=(5, 10, 20, 255))

# Badge.
badge_font = bold(38)
label = "PORADNIK"
bw = d.textlength(label, font=badge_font)
d.rounded_rectangle([X, 70, X + bw + 44, 70 + 62], radius=31, fill=(30, 185, 120, 255))
d.text((X + 22, 74), label, font=badge_font, fill=(5, 20, 14, 255))

outlined((X, 150), "Botysław", black(124), (255, 255, 255, 255))
outlined((X, 285), "Skaner", black(124), (255, 196, 64, 255))
outlined((X, 450), "krok po kroku", black(76), (255, 255, 255, 255), stroke=6)
outlined((X, 548), "od parowania do wysyłki wyników", bold(36), (170, 235, 205, 255), stroke=4)

# Soft shadow under the text.
shadow = text.split()[3].filter(ImageFilter.GaussianBlur(10))
glow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
glow.putalpha(shadow.point(lambda v: int(v * 0.7)))
img = Image.alpha_composite(img, glow)
img = Image.alpha_composite(img, text)
img.convert("RGB").save(out, quality=95)
print(out, img.size)
