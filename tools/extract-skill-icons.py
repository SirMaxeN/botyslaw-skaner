"""Cut skill icon references out of the game's sprite sheets.

Usage: extract-skill-icons.py <folder with SkillIcons.png, MegaSkillIcons.png, UltraSkillIcons.png, ApexSkillIcons.png>

The four sheets hold the artwork for 0, 1, 2 and 3 ascension stars (8x8 cells of 256 px, same cell per skill).
<Name>.png is the artwork without stars, <Name>_1.png to <Name>_3.png the starred ones. A starred file is written
only when it differs from every earlier one of that skill; the app falls back to the others. Every file keeps its
whole cell: the cell is the round slot in the game, so the artwork's place in it is part of what is compared.
"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image

CELLS = ["Meat", "Arrows", "Shout", "Berserk", "Thorns", "Worm", "Buff", "RainOfArrows", "CannonBarrage", "Morale",
         "Shuriken", "Meteorite", "Stampede", "Bomb", "Lightning", "HigherMorale", "StrafeRun", "Drone", "DeathStar",
         "Stomp", "GhostRush", "RisingBlades", "GiantForge", "InfiniteRenewal", "FiringSquad", "BarrelRoll", "EternalLeaves"]
OUT = Path(__file__).resolve().parent.parent / "app/src/main/assets/battle_skills"


def visible(image):
    pixels = np.asarray(image).astype(int).copy()
    pixels[pixels[..., 3] < 220] = 0
    return pixels


def main(folder):
    sheets = [Image.open(Path(folder) / f"{prefix}SkillIcons.png").convert("RGBA") for prefix in ("", "Mega", "Ultra", "Apex")]
    cell = sheets[0].width // 8
    for index, name in enumerate(CELLS):
        kept = []
        for stars, sheet in enumerate(sheets):
            x, y = index % 8 * cell, index // 8 * cell
            icon = sheet.crop((x, y, x + cell, y + cell))
            if icon.getbbox() is None or any(np.abs(visible(icon) - other).mean() < 0.5 for other in kept):
                continue
            kept.append(visible(icon))
            path = OUT / (f"{name}_{stars}.png" if stars else f"{name}.png")
            icon.thumbnail((128, 128), Image.LANCZOS)
            icon.save(path, optimize=True)
            print(path.name, icon.size, path.stat().st_size)


if __name__ == "__main__":
    main(sys.argv[1])
