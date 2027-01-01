"""Packs effect frames from the GPL-3.0 mod "Incoming" (ZentixUA) into atlases.
Run from the project folder:  python -I tools/import_incoming_fx.py <folder where its jar was unzipped>"""
import sys
import numpy as np
from PIL import Image

SRC = sys.argv[1] + '/assets/incoming/textures/fx/particle/'
OUT = 'src/main/resources/assets/realmissiles/textures/fx/'

def load(name):
    return Image.open(SRC + name + '.png').convert('RGBA')

def atlas(out, frames, cols, size):
    rows = (len(frames) + cols - 1) // cols
    sheet = Image.new('RGBA', (cols * size, rows * size))
    for i, frame in enumerate(frames):
        sheet.paste(frame.resize((size, size), Image.LANCZOS), (i % cols * size, i // cols * size))
    sheet.save(OUT + out + '.png', optimize=True)

def bake(kind, i):
    """Their smoke stores light from six directions for a shader. Flatten it to one lit grey picture."""
    a = np.asarray(load(f'{kind}6a_{i:02d}')).astype(float)
    b = np.asarray(load(f'{kind}6b_{i:02d}')).astype(float)
    lit = 0.55 * a[..., 1] + 0.3 * b[..., 2] + 0.2 * a[..., 0] + 0.15 * b[..., 0]
    top = max(np.percentile(lit[a[..., 3] > 128], 98), 1) if (a[..., 3] > 128).any() else 1
    grey = np.clip(70 + 185 * lit / top, 0, 255)
    return Image.fromarray(np.dstack([grey, grey, grey, a[..., 3]]).astype(np.uint8), 'RGBA')

atlas('fireball', [load(f'fireball_{i:02d}') for i in range(48)], 8, 128)
atlas('ball', [load(f'ball_{i:02d}') for i in range(16)], 4, 128)
for kind, out in (('eject', 'dirt'), ('crush', 'debris'), ('puff', 'smoke'), ('spray', 'column')):
    atlas(out, [bake(kind, i) for i in range(16)], 4, 128)
atlas('fire', [load(f'fire_{i:02d}') for i in range(8)], 4, 64)
for name in ('ring', 'flash', 'spark'):
    load(name).save(OUT + name + '.png')
