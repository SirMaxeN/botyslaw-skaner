"""Store screenshot 7: the scanner overlay over the game, the game blurred and dimmed behind it (user decision 2026-12-06)."""
import sys
from PIL import Image, ImageDraw, ImageFilter, ImageFont

src, out = sys.argv[1], sys.argv[2]
W, H, TOP = 1080, 2160, 330
BG = (11, 17, 29)
BOX = (24, 658, 866, 1152)  # the overlay panel in the 1080 x 2340 source screenshot

shot = Image.open(src).convert('RGB')
img = Image.new('RGB', (W, H), BG)
# The game, unreadable: strong blur and dimming so no names, chat or game art stand out.
game = shot.filter(ImageFilter.GaussianBlur(16))
game = Image.blend(game, Image.new('RGB', game.size, BG), .58)
img.paste(game.crop((0, 0, W, H - TOP)), (0, TOP))
# Fade from the caption area into the game.
fade = Image.new('L', (W, 260))
for y in range(260):
    ImageDraw.Draw(fade).line([(0, y), (W, y)], fill=int(255 * (1 - y / 259)))
img.paste(Image.new('RGB', (W, 260), BG), (0, TOP), fade)
# The overlay panel, sharp, with a soft mint glow.
panel = shot.crop(BOX)
px, py = BOX[0], BOX[1] + TOP
glow = Image.new('L', (W, H))
ImageDraw.Draw(glow).rounded_rectangle([px - 6, py - 6, px + panel.width + 6, py + panel.height + 6], 48, fill=200)
glow = glow.filter(ImageFilter.GaussianBlur(26))
img.paste(Image.new('RGB', (W, H), (114, 216, 181)), (0, 0), glow.point(lambda v: int(v * .55)))
mask = Image.new('L', panel.size)
ImageDraw.Draw(mask).rounded_rectangle([0, 0, panel.width - 1, panel.height - 1], 40, fill=255)
img.paste(panel, (px, py), mask)
# Caption.
F = 'C:/Windows/Fonts/'
d = ImageDraw.Draw(img)
d.text((64, 96), 'Skaner działa nad grą', font=ImageFont.truetype(F + 'segoeuib.ttf', 74), fill=(237, 242, 251))
d.text((64, 196), 'Botysław sam przewija listy i czyta liczby.', font=ImageFont.truetype(F + 'segoeui.ttf', 42), fill=(114, 216, 181))
d.text((64, 250), 'Ty tylko patrzysz. STOP kończy w każdej chwili.', font=ImageFont.truetype(F + 'segoeui.ttf', 42), fill=(158, 176, 200))
img.save(out, optimize=True)
print(out, img.size, img.mode)
