"""Draws the Star Track mark: a star leaning into its flight with a heartbeat cut through it. Writes the launcher icon, splash and notification icon, and prints the paths used in Logo.kt."""
import math, os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'app', 'src', 'main', 'res')
def star(cx, cy, k=1.0, tilt=11):
    outer = [36, 30, 28, 28, 30]; inner = 17; v = []
    for i in range(5):
        a = math.radians(-90 + tilt + 72 * i); v.append((cx + outer[i] * k * math.cos(a), cy + outer[i] * k * math.sin(a), 6.2 * k))
        a += math.radians(36); v.append((cx + inner * k * math.cos(a), cy + inner * k * math.sin(a), 3.2 * k))
    s = ''
    for i, (x, y, r) in enumerate(v):
        def to(p): d = math.hypot(p[0] - x, p[1] - y); return x + (p[0] - x) * r / d, y + (p[1] - y) * r / d
        a = to(v[i - 1]); b = to(v[(i + 1) % 10])
        s += f"{'M' if i == 0 else 'L'}{a[0]:.2f},{a[1]:.2f}Q{x:.2f},{y:.2f} {b[0]:.2f},{b[1]:.2f}"
    return s + 'Z'
def pulse(cx, cy, k=1.0):
    p = [(-45, 4), (-13, 4), (-7.5, -5.5), (-.5, 10.5), (6.5, -11), (11.5, 4), (45, 4)]
    return 'M' + 'L'.join(f'{cx + x * k:.2f},{cy + y * k:.2f}' for x, y in p)
def vector(size, view, body): return f'<?xml version="1.0" encoding="utf-8"?>\n<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="{size}dp" android:height="{size}dp" android:viewportWidth="{view}" android:viewportHeight="{view}">\n{body}</vector>\n'
def fill(d, c): return f'    <path android:fillColor="{c}" android:pathData="{d}" />\n'
def stroke(d, c, w): return f'    <path android:strokeColor="{c}" android:strokeWidth="{w}" android:strokeLineCap="round" android:strokeLineJoin="round" android:pathData="{d}" />\n'
def put(p, s): f = os.path.join(RES, p); os.makedirs(os.path.dirname(f), exist_ok=True); open(f, 'w', encoding='utf-8', newline='\n').write(s)
def mark(cx, cy, k, lime, dark, w=4.6):
    out = pulse(cx, cy, k).split('L'); left = 'L'.join(out[:2]); right = 'M' + 'L'.join(out[5:]); mid = pulse(cx, cy, k)
    return stroke(left, lime, w * k) + stroke(right, lime, w * k) + fill(star(cx, cy, k), lime) + \
        f'    <group><clip-path android:pathData="{star(cx, cy, k)}" />\n    ' + stroke(mid, dark, w * k) + '    </group>\n'
LIME, DARK = '#C6F24E', '#11130F'
put('drawable/ic_fg.xml', vector(108, 108, mark(54, 55, .82, LIME, DARK)))
put('drawable/ic_bg.xml', vector(108, 108, fill('M0,0h108v108h-108z', DARK)))
put('drawable/ic_mono.xml', vector(108, 108, fill(star(54, 55, .82), '#FFFFFF')))
put('drawable/ic_splash.xml', vector(288, 288, mark(144, 146, 1.75, LIME, DARK)))
put('drawable/ic_note.xml', vector(24, 24, fill(star(12, 12.6, .33), '#FFFFFF')))
put('mipmap-anydpi-v26/ic_launcher.xml', '<?xml version="1.0" encoding="utf-8"?>\n<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n    <background android:drawable="@drawable/ic_bg" />\n    <foreground android:drawable="@drawable/ic_fg" />\n    <monochrome android:drawable="@drawable/ic_mono" />\n</adaptive-icon>\n')
print('STAR', star(50, 52, 1.12)); print('LEFT', 'L'.join(pulse(50, 52, 1.12).split('L')[:2])); print('RIGHT', 'M' + 'L'.join(pulse(50, 52, 1.12).split('L')[5:])); print('PULSE', pulse(50, 52, 1.12))
if len(sys.argv) > 1:
    open(sys.argv[1], 'w').write(f'<body style="margin:0;background:#888;display:flex;gap:24px;padding:24px">' + ''.join(f'<svg width="{s}" height="{s}" viewBox="18 18 72 72" style="border-radius:{s*.24}px;background:{DARK}"><defs><clipPath id="c{s}"><path d="{star(54,55,.82)}"/></clipPath></defs><path d="{pulse(54,55,.82)}" fill="none" stroke="{LIME}" stroke-width="3.8" stroke-linecap="round" stroke-linejoin="round"/><path d="{star(54,55,.82)}" fill="{LIME}"/><path clip-path="url(#c{s})" d="{pulse(54,55,.82)}" fill="none" stroke="{DARK}" stroke-width="3.8" stroke-linejoin="round"/></svg>' for s in (320, 96, 48)) + '</body>')
