"""Draws Beam's icons: the white tile with the play mark from the website."""
from PIL import Image, ImageDraw
import os
OUT = os.path.join(os.path.dirname(__file__), '..')
def mark(n, live=False, pad=0.0):
    k = 8; S = n * k; im = Image.new('RGBA', (S, S)); d = ImageDraw.Draw(im); p = S * pad
    d.rounded_rectangle((p, p, S - p - 1, S - p - 1), (S - 2 * p) * 0.28, fill='#fafafa')
    u = (S - 2 * p) / 32; d.polygon([(p + 11 * u, p + 9.5 * u), (p + 11 * u, p + 22.5 * u), (p + 22 * u, p + 16 * u)], fill='#09090b')
    d.line([(p + 11 * u, p + 9.5 * u), (p + 22 * u, p + 16 * u), (p + 11 * u, p + 22.5 * u), (p + 11 * u, p + 9.5 * u)], fill='#09090b', width=int(1.4 * u), joint='curve')
    if live:
        r = S * 0.24; d.ellipse((S - 2 * r - S * .02, S - 2 * r - S * .02, S - S * .02, S - S * .02), fill='#09090b'); r2 = r * .74; c = S - r - S * .02; d.ellipse((c - r2, c - r2, c + r2, c + r2), fill='#ff5a6a')
    return im.resize((n, n), Image.LANCZOS)
img = os.path.join(OUT, 'src', 'ui', 'img')
mark(256).save(os.path.join(img, 'icon.png')); mark(32).save(os.path.join(img, 'tray.png')); mark(32, True).save(os.path.join(img, 'tray-live.png'))
d = Image.new('RGBA', (128, 128)); ImageDraw.Draw(d).ellipse((14, 14, 113, 113), fill='#ff5a6a'); d.resize((16, 16), Image.LANCZOS).save(os.path.join(img, 'dot.png'))
sizes = [16, 20, 24, 32, 40, 48, 64, 128, 256]
mark(256).save(os.path.join(OUT, 'build', 'icon.ico'), sizes=[(s, s) for s in sizes], append_images=[mark(s) for s in sizes[:-1]])
print('icons ok')
