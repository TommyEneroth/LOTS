"""Generate the Lord of the Strings app icon at every Android density.

The redesign brief:
  · cello body in burnished antique gold against rich oak
  · subtle gold ring frame (regal / Lord-of-the-Strings touch)
  · "LOTS" wordmark in serif gold below the body
  · brand palette: antique_gold #C9A84C / oak_dark #2C1810 / oak_deep #1C0E07

Outputs (writes in-place into app/src/main/res):

  drawable/ic_launcher_foreground.xml   — adaptive vector (cello + LOTS)
  drawable/ic_launcher_background.xml   — adaptive vector (oak + ring frame)
  drawable/ic_launcher_monochrome.xml   — themed-icon silhouette (no text)
  mipmap-{m,h,xh,xxh,xxxh}dpi/ic_launcher.png         — legacy square
  mipmap-{m,h,xh,xxh,xxxh}dpi/ic_launcher_round.png   — legacy round
  mipmap-{m,h,xh,xxh,xxxh}dpi/ic_launcher_adaptive_back.png  — adaptive back
  mipmap-{m,h,xh,xxh,xxxh}dpi/ic_launcher_adaptive_fore.png  — adaptive fore

Run:  python gen_app_icon.py     (from the repo root)
"""
import os
from PIL import Image, ImageDraw, ImageFilter, ImageFont
from fontTools.ttLib import TTFont
from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.transformPen import TransformPen
from fontTools.misc.transform import Transform

REPO       = os.path.dirname(os.path.abspath(__file__))
RES_ROOT   = os.path.join(REPO, "app", "src", "main", "res")
FONT_PATH  = "/usr/share/fonts/truetype/dejavu/DejaVuSerif-Bold.ttf"

# Brand palette
GOLD       = "#C9A84C"   # antique_gold — the cello + LOTS text
GOLD_DIM   = "#8A6E2A"   # bridge + accents
OAK_DARK   = "#2C1810"   # background body
OAK_DEEP   = "#1C0E07"   # background edges
OAK_GRAIN  = "#3E2215"   # subtle grain
IVORY      = "#F4E4C1"   # strings
BRASS      = "#D4A42A"   # ring frame

# Density bucket → pixel size for legacy ic_launcher.png (48dp baseline).
LEGACY_SIZES = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
# Adaptive icons are 108dp logical. Per-density pixel sizes:
ADAPTIVE_SIZES = {"mdpi": 108, "hdpi": 162, "xhdpi": 216, "xxhdpi": 324, "xxxhdpi": 432}

# Vector-drawable viewport — Android adaptive icons are always 108x108 logical.
VP = 108


# ─────────────────────────────────────────────────────────────────────
# Font glyph extraction — used to bake "LOTS" into vector path data.
# ─────────────────────────────────────────────────────────────────────
def measure_glyph(font, char):
    cmap = font.getBestCmap()
    glyph_set = font.getGlyphSet()
    return glyph_set[cmap[ord(char)]].width

def glyph_to_pathdata(font, char, scale, dx, baseline_y):
    """Return SVG path data for `char`, transformed into the icon's
    coordinate system (top-left origin, descending Y).  `dx` and
    `baseline_y` are in icon units; `scale` converts from font units."""
    cmap = font.getBestCmap()
    glyph_set = font.getGlyphSet()
    svg_pen = SVGPathPen(glyph_set)
    # Translate then scale-with-Y-flip — applied right-to-left on points,
    # so a glyph point P ends up at (dx + scale*P.x, baseline_y - scale*P.y).
    t = Transform().translate(dx, baseline_y).scale(scale, -scale)
    pen = TransformPen(svg_pen, t)
    glyph_set[cmap[ord(char)]].draw(pen)
    return svg_pen.getCommands()

def build_lots_paths():
    """Return (combined_pathdata, total_width) for the 'LOTS' wordmark
    centred on x=54, baseline at y=92, drawn from DejaVu Serif Bold."""
    font = TTFont(FONT_PATH)
    units_per_em = font["head"].unitsPerEm  # 2048 for DejaVu

    # Cap-height target in icon units.  6 reads cleanly at small sizes
    # while leaving the cello room.
    CAP_TARGET = 6.5
    # Approximate cap-height in font units.  OS/2.sCapHeight is only set
    # on OS/2 version 2+; DejaVu's table is older, so fall back to the
    # well-known DejaVu Serif Bold cap-height of 1493 font units.
    cap_height = getattr(font["OS/2"], "sCapHeight", None) or 1493
    scale = CAP_TARGET / cap_height

    chars = list("LOTS")
    widths = [measure_glyph(font, c) * scale for c in chars]
    TRACK = 0.4   # tiny extra letter-spacing for clarity at icon sizes
    total = sum(widths) + TRACK * (len(chars) - 1)

    start_x = 54 - total / 2
    baseline_y = 92

    pieces = []
    x = start_x
    for c, w in zip(chars, widths):
        pieces.append(glyph_to_pathdata(font, c, scale, x, baseline_y))
        x += w + TRACK
    return " ".join(pieces), total


# ─────────────────────────────────────────────────────────────────────
# Vector drawable XML generators (adaptive icon system, runtime-rendered).
# ─────────────────────────────────────────────────────────────────────
# ─── Cello geometry (icon units, 108×108 viewport) ───────────────────
# Real cello proportions: lower bout ~40cm, upper bout ~24cm, waist ~17cm,
# so lower:upper:waist ≈ 2.4:1.4:1.0.  We approximate as two ellipses with
# a waist connector so the figure-8 silhouette stays unambiguous at small
# sizes.  Upper bout (r=12) and lower bout (rx=18 ry=14) overlap a 16×6
# waist rectangle that fills the gap.
UB_CX, UB_CY, UB_R   = 54, 44, 12        # upper bout disc
LB_CX, LB_CY, LB_RX, LB_RY = 54, 72, 18, 14   # lower bout ellipse

# Waist: a trapezoid that overlaps both ellipses so the join is smooth.
# Top edge matches the upper bout chord at y=52, bottom edge matches the
# lower bout chord at y=62 — the trapezoid widens slightly going down,
# which echoes how a real cello's lower bout is wider than the upper.
WAIST_TOP_Y, WAIST_BOT_Y = 52, 62
WAIST_TOP_HALF, WAIST_BOT_HALF = 8, 10   # half-widths

# Vector path data — Android VectorDrawable arcs.  M to leftmost edge
# of the ellipse, then two half-arcs to traverse it.
CELLO_UPPER  = f"M {UB_CX-UB_R},{UB_CY} a {UB_R},{UB_R} 0 1,0 {UB_R*2},0 a {UB_R},{UB_R} 0 1,0 -{UB_R*2},0 Z"
CELLO_LOWER  = f"M {LB_CX-LB_RX},{LB_CY} a {LB_RX},{LB_RY} 0 1,0 {LB_RX*2},0 a {LB_RX},{LB_RY} 0 1,0 -{LB_RX*2},0 Z"
CELLO_WAIST  = (
    f"M {54-WAIST_TOP_HALF},{WAIST_TOP_Y} "
    f"L {54+WAIST_TOP_HALF},{WAIST_TOP_Y} "
    f"L {54+WAIST_BOT_HALF},{WAIST_BOT_Y} "
    f"L {54-WAIST_BOT_HALF},{WAIST_BOT_Y} Z"
)

CELLO_NECK   = "M51,20 h6 v12 h-6 z"
CELLO_PEGBOX = "M48.5,16 h11 v6 h-11 z"
CELLO_SCROLL = "M54,12 m-3.5,0 a3.5,3.5 0 1,0 7,0 a3.5,3.5 0 1,0 -7,0 Z"
CELLO_SCROLL_INNER = "M54,12 m-1.6,0 a1.6,1.6 0 1,0 3.2,0 a1.6,1.6 0 1,0 -3.2,0 Z"

# Bridge sits on the lower bout, slightly above its centre.
CELLO_BRIDGE = "M47,66 h14 v1.6 h-14 z"

# F-holes — thin tall ovals in oak (negative space against the gold body).
# Real f-holes are S-shaped, but at icon size two simple ovals read more
# clearly as "string instrument" than a fussier curve would.
F_HOLE_LEFT  = "M43,60 m-1.2,0 a1.2,5 0 1,0 2.4,0 a1.2,5 0 1,0 -2.4,0 Z"
F_HOLE_RIGHT = "M65,60 m-1.2,0 a1.2,5 0 1,0 2.4,0 a1.2,5 0 1,0 -2.4,0 Z"

# Strings — drawn as thin filled rectangles (system tinting hits every pixel).
STRINGS = (
    "M50.5,20 h0.6 v50 h-0.6 z "
    "M52.5,20 h0.6 v50 h-0.6 z "
    "M54.9,20 h0.6 v50 h-0.6 z "
    "M56.9,20 h0.6 v50 h-0.6 z"
)

# Outer thin ring frame — gives the icon a regal coin/medallion feel.
RING_OUTER = "M54,54 m-49,0 a49,49 0 1,0 98,0 a49,49 0 1,0 -98,0 Z"
RING_INNER = "M54,54 m-46,0 a46,46 0 1,0 92,0 a46,46 0 1,0 -92,0 Z"


def write_foreground_vector(lots_pathdata):
    """Cello + LOTS, in antique gold; transparent background (the adaptive
    background drawable provides the canvas)."""
    return f"""<?xml version="1.0" encoding="utf-8"?>
<!--
  Adaptive-icon foreground.  Cello in burnished antique gold above the
  "LOTS" wordmark — drawn directly from DejaVu Serif Bold via
  gen_app_icon.py so the glyphs match the wordmark used elsewhere.
  Safe zone is the inner 66dp circle of this 108dp viewport.
-->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">

    <!-- Cello body — upper bout + waist + lower bout -->
    <path android:fillColor="{GOLD}" android:pathData="{CELLO_UPPER}" />
    <path android:fillColor="{GOLD}" android:pathData="{CELLO_WAIST}" />
    <path android:fillColor="{GOLD}" android:pathData="{CELLO_LOWER}" />

    <!-- Neck / pegbox / scroll -->
    <path android:fillColor="{GOLD}" android:pathData="{CELLO_NECK}" />
    <path android:fillColor="{GOLD}" android:pathData="{CELLO_PEGBOX}" />
    <path android:fillColor="{GOLD}" android:pathData="{CELLO_SCROLL}" />
    <path android:fillColor="{OAK_DARK}" android:pathData="{CELLO_SCROLL_INNER}" />

    <!-- Bridge -->
    <path android:fillColor="{GOLD_DIM}" android:pathData="{CELLO_BRIDGE}" />

    <!-- F-holes — narrow oak ovals carved into the body -->
    <path android:fillColor="{OAK_DARK}" android:pathData="{F_HOLE_LEFT}" />
    <path android:fillColor="{OAK_DARK}" android:pathData="{F_HOLE_RIGHT}" />

    <!-- Strings — ivory, slightly transparent -->
    <path android:fillColor="#B0F4E4C1" android:pathData="{STRINGS}" />

    <!-- LOTS wordmark — serif glyphs baked from DejaVu Serif Bold -->
    <path android:fillColor="{GOLD}" android:pathData="{lots_pathdata}" />

</vector>
"""


def write_background_vector():
    """Solid oak with a thin double gold ring frame (regal touch)."""
    return f"""<?xml version="1.0" encoding="utf-8"?>
<!--
  Adaptive-icon background.  Solid oak base plus a subtle double-ring
  frame in brass — outer ring sits just inside the canvas edge so it
  survives the launcher's mask, inner ring tightens the composition.
-->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">

    <!-- Full canvas in deep oak -->
    <path android:fillColor="{OAK_DARK}"
          android:pathData="M0,0 h108 v108 h-108 z" />

    <!-- Outer thin gold ring -->
    <path android:fillColor="{GOLD_DIM}"
          android:fillType="evenOdd"
          android:pathData="M54,54 m-50,0 a50,50 0 1,0 100,0 a50,50 0 1,0 -100,0 Z M54,54 m-49.2,0 a49.2,49.2 0 1,0 98.4,0 a49.2,49.2 0 1,0 -98.4,0 Z" />

    <!-- Inner brass ring -->
    <path android:fillColor="{BRASS}"
          android:fillType="evenOdd"
          android:pathData="M54,54 m-46,0 a46,46 0 1,0 92,0 a46,46 0 1,0 -92,0 Z M54,54 m-45.4,0 a45.4,45.4 0 1,0 90.8,0 a45.4,45.4 0 1,0 -90.8,0 Z" />

</vector>
"""


def write_monochrome_vector():
    """Themed-icon silhouette — no text, no rings, single-fill cello so
    the launcher can re-tint it to match the wallpaper theme."""
    return f"""<?xml version="1.0" encoding="utf-8"?>
<!--
  Themed-icon (monochrome) layer for Android 13+.  System strips colour
  and re-tints the silhouette to match the user's wallpaper theme, so
  every path uses a single opaque fill and no detail decoration is used.
-->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">

    <path android:fillColor="#FFFFFFFF" android:pathData="{CELLO_UPPER}" />
    <path android:fillColor="#FFFFFFFF" android:pathData="{CELLO_WAIST}" />
    <path android:fillColor="#FFFFFFFF" android:pathData="{CELLO_LOWER}" />
    <path android:fillColor="#FFFFFFFF" android:pathData="{CELLO_NECK}" />
    <path android:fillColor="#FFFFFFFF" android:pathData="{CELLO_PEGBOX}" />
    <path android:fillColor="#FFFFFFFF" android:pathData="{CELLO_SCROLL}" />

</vector>
"""


# ─────────────────────────────────────────────────────────────────────
# PNG renderers (PIL).  Used for legacy fallbacks at every density.
# ─────────────────────────────────────────────────────────────────────
def hex2rgb(h, alpha=255):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), alpha)


def render_foreground_rgba(size_px):
    """Paint the foreground (cello + LOTS) on transparent canvas, in
    pixels.  Mirrors the vector design as closely as possible so the
    legacy PNG fallback looks like the same icon."""
    img = Image.new("RGBA", (size_px, size_px), (0, 0, 0, 0))
    d = ImageDraw.Draw(img, "RGBA")
    s = size_px / VP   # px per icon unit

    def U(x): return x * s
    def XY(x, y): return (U(x), U(y))

    # Cello body — two ellipses + trapezoid waist, mirroring the vector.
    d.ellipse([XY(UB_CX - UB_R, UB_CY - UB_R),
               XY(UB_CX + UB_R, UB_CY + UB_R)], fill=hex2rgb(GOLD))
    d.polygon([
        XY(54 - WAIST_TOP_HALF, WAIST_TOP_Y),
        XY(54 + WAIST_TOP_HALF, WAIST_TOP_Y),
        XY(54 + WAIST_BOT_HALF, WAIST_BOT_Y),
        XY(54 - WAIST_BOT_HALF, WAIST_BOT_Y),
    ], fill=hex2rgb(GOLD))
    d.ellipse([XY(LB_CX - LB_RX, LB_CY - LB_RY),
               XY(LB_CX + LB_RX, LB_CY + LB_RY)], fill=hex2rgb(GOLD))

    # Neck + pegbox + scroll
    d.rectangle([XY(51, 20), XY(57, 32)], fill=hex2rgb(GOLD))
    d.rectangle([XY(48.5, 16), XY(59.5, 22)], fill=hex2rgb(GOLD))
    d.ellipse([XY(50.5, 8.5), XY(57.5, 15.5)], fill=hex2rgb(GOLD))
    d.ellipse([XY(52.4, 10.4), XY(55.6, 13.6)], fill=hex2rgb(OAK_DARK))

    # Bridge
    d.rectangle([XY(47, 66), XY(61, 67.6)], fill=hex2rgb(GOLD_DIM))

    # F-holes — narrow oak ovals carved into the body.
    for cx in (43, 65):
        d.ellipse([XY(cx - 1.2, 60 - 5), XY(cx + 1.2, 60 + 5)],
                  fill=hex2rgb(OAK_DARK))

    # Strings — ivory @ 70 % alpha
    string_alpha = hex2rgb(IVORY, 180)
    for sx in (50.8, 52.8, 55.2, 57.2):
        d.line([XY(sx, 20), XY(sx, 70)], fill=string_alpha, width=max(1, int(0.6 * s)))

    # LOTS — serif gold below the body
    cap_target_px = U(6.5)
    try:
        font = ImageFont.truetype(FONT_PATH, int(cap_target_px * 1.55))
    except Exception:
        font = ImageFont.load_default()
    text = "LOTS"
    bbox = d.textbbox((0, 0), text, font=font)
    tw, th = bbox[2] - bbox[0], bbox[3] - bbox[1]
    tx = (size_px - tw) / 2 - bbox[0]
    ty = U(86) - bbox[1]
    d.text((tx, ty), text, font=font, fill=hex2rgb(GOLD))

    return img


def render_background_rgba(size_px):
    """Solid oak with the inner double brass ring."""
    img = Image.new("RGBA", (size_px, size_px), hex2rgb(OAK_DARK))
    d = ImageDraw.Draw(img, "RGBA")
    s = size_px / VP

    def disc(cx, cy, r, fill):
        d.ellipse([(cx - r, cy - r), (cx + r, cy + r)], fill=fill)

    cx = cy = size_px / 2

    # Outer dim-gold ring (50→49.2 → ~0.8u thick)
    disc(cx, cy, 50 * s, hex2rgb(GOLD_DIM))
    disc(cx, cy, 49.2 * s, hex2rgb(OAK_DARK))
    # Inner brass ring (46→45.4)
    disc(cx, cy, 46 * s, hex2rgb(BRASS))
    disc(cx, cy, 45.4 * s, hex2rgb(OAK_DARK))

    return img


def render_full_icon(size_px, round_mask=False):
    """Composite background + foreground; optionally clip to a circle."""
    bg = render_background_rgba(size_px)
    fg = render_foreground_rgba(size_px)
    bg.alpha_composite(fg)
    if round_mask:
        mask = Image.new("L", (size_px, size_px), 0)
        ImageDraw.Draw(mask).ellipse([(0, 0), (size_px, size_px)], fill=255)
        out = Image.new("RGBA", (size_px, size_px), (0, 0, 0, 0))
        out.paste(bg, (0, 0), mask=mask)
        return out
    return bg


# Cubic bezier polygon approximation — needed because PIL has no native
# bezier rendering.  Walks the path in chunks of (anchor, c1, c2, anchor).
def bezier_polygon(pts, steps=24):
    out = [pts[0]]
    i = 1
    while i + 2 < len(pts):
        p0 = out[-1]
        p1 = pts[i]
        p2 = pts[i + 1]
        p3 = pts[i + 2]
        for k in range(1, steps + 1):
            t = k / steps
            mt = 1 - t
            x = mt**3 * p0[0] + 3 * mt**2 * t * p1[0] + 3 * mt * t**2 * p2[0] + t**3 * p3[0]
            y = mt**3 * p0[1] + 3 * mt**2 * t * p1[1] + 3 * mt * t**2 * p2[1] + t**3 * p3[1]
            out.append((x, y))
        i += 3
    return out


# ─────────────────────────────────────────────────────────────────────
# Driver
# ─────────────────────────────────────────────────────────────────────
def main():
    # Vector drawables
    lots_pd, lots_w = build_lots_paths()
    print(f"LOTS wordmark width = {lots_w:.1f} icon units")

    write_text(os.path.join(RES_ROOT, "drawable", "ic_launcher_foreground.xml"),
               write_foreground_vector(lots_pd))
    write_text(os.path.join(RES_ROOT, "drawable", "ic_launcher_background.xml"),
               write_background_vector())
    write_text(os.path.join(RES_ROOT, "drawable", "ic_launcher_monochrome.xml"),
               write_monochrome_vector())

    # PNG fallbacks — legacy + adaptive-as-PNG (the existing project keeps
    # an adaptive-back PNG for inspection, even though Android resolves
    # the vector at runtime).
    for bucket, sz in LEGACY_SIZES.items():
        d = os.path.join(RES_ROOT, f"mipmap-{bucket}")
        os.makedirs(d, exist_ok=True)
        render_full_icon(sz, round_mask=False).save(os.path.join(d, "ic_launcher.png"))
        render_full_icon(sz, round_mask=True ).save(os.path.join(d, "ic_launcher_round.png"))

    for bucket, sz in ADAPTIVE_SIZES.items():
        d = os.path.join(RES_ROOT, f"mipmap-{bucket}")
        os.makedirs(d, exist_ok=True)
        render_background_rgba(sz).save(os.path.join(d, "ic_launcher_adaptive_back.png"))
        render_foreground_rgba(sz).save(os.path.join(d, "ic_launcher_adaptive_fore.png"))

    print("All icon assets regenerated.")


def write_text(path, content):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        f.write(content)
    print("wrote", os.path.relpath(path, REPO))


if __name__ == "__main__":
    main()
