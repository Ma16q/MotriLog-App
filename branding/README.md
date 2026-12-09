# MotriLog brand assets

The full identity (palette, type, patterns, voice) is in the team's MotriLog design system page.

## The idea
The car's dashboard: navy is the instrument cluster, amber is the signal light, and
green / orange / red are the warning lights (on track, due soon, overdue).
The logo is a gauge of five service intervals, three filled in amber, with a check-mark needle.

## Files
| File | Use |
|---|---|
| `motrilog-app-icon.svg`, `motrilog-app-icon-512.png` | App icon (slides, store listing) |
| `motrilog-mark-color.svg` | Mark on light backgrounds |
| `motrilog-mark-on-dark.svg` | Mark on navy / dark backgrounds |
| `motrilog-mark-navy.svg` | One-colour mark |
| `motrilog-lockup-en.svg`, `motrilog-lockup-en-dark.svg`, `motrilog-lockup-ar.svg` | Mark + wordmark |
| `logo.py` | Generates the mark's geometry (also the Android `ic_launcher_foreground.xml`) |

## Palette
| Token | Hex | Use |
|---|---|---|
| navy-700 / navy-900 | `#0E2A47` / `#0B1F33` | Toolbar, hero panels, splash |
| amber-500 | `#F5A524` | Add button, progress, amounts on navy (never text on white) |
| amber-700 | `#8F5500` | Amber as text on light |
| background / surface | `#F3F5F8` / `#FFFFFF` | Page / cards |
| ink / ink-secondary | `#13202E` / `#5B6B7B` | Text |
| status ok / soon / overdue (fill) | `#1F9D62` / `#E88A0C` / `#D93F3F` | Bars, strips, dots |
| status ok / soon / overdue (text) | `#17784A` / `#9C5000` / `#BF2C2C` | Status words (≥ 4.5:1) |

Fonts: Roboto / Noto Sans Arabic in the app (system); IBM Plex Sans Arabic for slides and the report.
