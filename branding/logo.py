"""Generates the MotriLog mark: a 5-segment gauge whose needle is a check mark."""
import math, sys
NAVY_TOP, NAVY_BOTTOM = '#17395C', '#0B1F33'
AMBER = '#F5A524'
TRACK = '#FFFFFF'  # used with alpha
CX, CY, R, W = 54.0, 57.0, 24.0, 6.0
SEG, GAP, START = 5, 21.0, 135.0  # 270 degrees, clockwise through the top
FILLED = 3

def pt(a):
    r = math.radians(a)
    return CX + R * math.cos(r), CY + R * math.sin(r)

def arc(a0, a1):
    x0, y0 = pt(a0); x1, y1 = pt(a1)
    large = 1 if (a1 - a0) > 180 else 0
    return f'M{x0:.2f},{y0:.2f} A{R:.0f},{R:.0f} 0 {large},1 {x1:.2f},{y1:.2f}'

span = 270.0 / SEG
segments = []
for i in range(SEG):
    a0 = START + i * span + GAP / 2
    a1 = START + (i + 1) * span - GAP / 2
    segments.append((arc(a0, a1), i < FILLED))
boundary = START + FILLED * span  # needle direction
d = (math.cos(math.radians(boundary)), math.sin(math.radians(boundary)))
V = (CX - 3.5, CY + 6.5)               # check-mark vertex
short = (V[0] - 7.5, V[1] - 7.5)       # short arm, up-left
long_ = (V[0] + d[0] * 22, V[1] + d[1] * 22)  # long arm points at the boundary
check = f'M{short[0]:.2f},{short[1]:.2f} L{V[0]:.2f},{V[1]:.2f} L{long_[0]:.2f},{long_[1]:.2f}'

def svg(background=True, mono=None, size=108):
    out = [f'<svg xmlns="http://www.w3.org/2000/svg" width="{size}" height="{size}" viewBox="0 0 108 108">']
    if background:
        out.append('<defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1">'
                   f'<stop offset="0" stop-color="{NAVY_TOP}"/><stop offset="1" stop-color="{NAVY_BOTTOM}"/></linearGradient></defs>')
        out.append(f'<rect width="108" height="108" rx="24" fill="{NAVY_BOTTOM}"/>')
        out.append('<rect width="108" height="108" rx="24" fill="url(#g)"/>')
    for path, filled in segments:
        col = mono or (AMBER if filled else TRACK)
        op = '1' if (filled or mono) else '0.28'
        out.append(f'<path d="{path}" fill="none" stroke="{col}" stroke-opacity="{op}" stroke-width="{W}" stroke-linecap="round"/>')
    out.append(f'<path d="{check}" fill="none" stroke="{mono or "#FFFFFF"}" stroke-width="6" stroke-linecap="round" stroke-linejoin="round"/>')
    out.append('</svg>')
    return '\n'.join(out)

def android_foreground(mono=False):
    out = ['<?xml version="1.0" encoding="utf-8"?>',
           '<!-- MotriLog mark: a 5-segment service gauge; the needle is a check mark ("on time"). Generated, do not edit by hand. -->',
           '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
           '    android:width="108dp"', '    android:height="108dp"',
           '    android:viewportWidth="108"', '    android:viewportHeight="108">']
    for path, filled in segments:
        col = '#FFFFFFFF' if mono else (AMBER if filled else '#47FFFFFF')
        out.append(f'    <path android:pathData="{path}" android:strokeColor="{col}" android:strokeWidth="{W}" android:strokeLineCap="round" />')
    out.append(f'    <path android:pathData="{check}" android:strokeColor="#FFFFFF" android:strokeWidth="6" android:strokeLineCap="round" android:strokeLineJoin="round" />')
    out.append('</vector>')
    return '\n'.join(out) + '\n'

if __name__ == '__main__':
    outdir = sys.argv[1]
    open(f'{outdir}/motrilog-icon.svg', 'w').write(svg())
    open(f'{outdir}/motrilog-mark-white.svg', 'w').write(svg(background=False, mono='#FFFFFF'))
    open(f'{outdir}/motrilog-mark-navy.svg', 'w').write(svg(background=False, mono='#0E2A47'))
    open(f'{outdir}/ic_launcher_foreground.xml', 'w').write(android_foreground())
    open(f'{outdir}/ic_mark_mono.xml', 'w').write(android_foreground(mono=True))
    print('boundary', boundary, 'check', check)
