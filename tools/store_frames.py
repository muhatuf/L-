"""Store pictures for LH GO: framed screenshots and the Play feature graphic.

    python tools/store_frames.py frames <raw dir> <out dir> <play|appstore> <fr|en>
    python tools/store_frames.py feature <out.png>

Raw screenshots are named "<n>-<screen>.png" (as the iPhone screenshot run on
GitHub and the Android steps in docs/store/README.md make them). Each becomes
a picture with a caption above it, on the app's navy:
  play      1080 x 1920 (9:16, Google Play phone screenshots)
  appstore  1320 x 2868 (6.9-inch iPhone, App Store Connect)
Needs Pillow. Fonts: Big Shoulders, already in the app (OFL).
"""
import math
import pathlib
import sys

from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = pathlib.Path(__file__).resolve().parent.parent
FONTS = ROOT / "composeApp/src/commonMain/composeResources/font"
TITLE_FONT = FONTS / "bigshoulders_display_extrabold.ttf"
SUB_FONT = FONTS / "bigshoulders_display_bold.ttf"

NAVY_TOP = (11, 60, 93)       # #0B3C5D, the app's Manche blue
NAVY_BOTTOM = (19, 92, 134)
ORANGE = (255, 170, 135)      # a light take on the app's #FF6B35, readable on navy

# Screen -> (French title, French line), (English title, English line)
CAPTIONS = {
    "now": (("Le Havre, en direct", "Météo, pluie, mer et Indice Plage"),
            ("Le Havre, live", "Weather, rain, sea and the Beach Index")),
    "move": (("Bus et trams en temps réel", "Les prochains passages autour de vous"),
             ("Buses and trams, live", "The next departures around you")),
    "discover": (("Les bonnes adresses", "À voir, manger, boire un verre, près de vous"),
                 ("Where to go", "Sights, food and drinks near you")),
    "explore": (("Tout l'agenda du Havre", "Concerts, expos, spectacles, festivals"),
                ("Everything on in Le Havre", "Concerts, exhibitions, shows, festivals")),
    "essentials": (("L'essentiel, à portée de main", "Urgences, défibrillateurs, toilettes"),
                   ("The essentials, close at hand", "Emergencies, defibrillators, toilets")),
    "map": (("La ville sur une carte", "Lieux à voir, bus et trams en direct"),
            ("The city on a map", "Sights, live buses and trams")),
    "tides": (("Les marées du Havre", "La courbe, la pleine mer, la tenue du plein"),
              ("Le Havre's tides", "The curve, high water, the long stand")),
    "evening": (("Que faire ce soir ?", "Les sorties et les restos ouverts"),
                ("What's on tonight?", "Shows, concerts, restaurants still open")),
}

# Order on the stores: the strongest first.
ORDER = ["now", "move", "explore", "tides", "evening", "discover", "map", "essentials"]

LAYOUTS = {
    #           canvas        caption h  title  line  corner  bottom margin
    "play": ((1080, 1920), 372, 100, 52, 44, 56),
    "appstore": ((1320, 2868), 560, 132, 66, 110, 84),
}


def gradient(size):
    w, h = size
    img = Image.new("RGB", size)
    px = img.load()
    for y in range(h):
        t = y / (h - 1)
        c = tuple(round(a + (b - a) * t) for a, b in zip(NAVY_TOP, NAVY_BOTTOM))
        for x in range(w):
            px[x, y] = c
    return img


def fit_font(path, text, size, max_w):
    while size > 20:
        f = ImageFont.truetype(str(path), size)
        if f.getbbox(text)[2] <= max_w:
            return f
        size -= 2
    return ImageFont.truetype(str(path), size)


def centered(draw, y, text, font, fill, width):
    l, t, r, b = font.getbbox(text)
    draw.text(((width - (r - l)) / 2 - l, y - t), text, font=font, fill=fill)
    return b - t


def rounded(img, radius):
    mask = Image.new("L", img.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, img.size[0] - 1, img.size[1] - 1), radius, fill=255)
    out = Image.new("RGBA", img.size)
    out.paste(img, (0, 0), mask)
    return out, mask


def frame(raw_path, screen, lang, kind):
    (w, h), cap_h, title_px, line_px, corner, bottom = LAYOUTS[kind]
    title, line = CAPTIONS[screen][0 if lang == "fr" else 1]
    canvas = gradient((w, h)).convert("RGBA")
    draw = ImageDraw.Draw(canvas)
    margin = round(w * 0.07)
    tf = fit_font(TITLE_FONT, title, title_px, w - 2 * margin)
    lf = fit_font(SUB_FONT, line, line_px, w - 2 * margin)
    th = tf.getbbox(title)[3] - tf.getbbox(title)[1]
    lh = lf.getbbox(line)[3] - lf.getbbox(line)[1]
    gap = round(line_px * 0.55)
    top = (cap_h - th - gap - lh) / 2 + round(h * 0.01)
    centered(draw, top, title, tf, (255, 255, 255), w)
    centered(draw, top + th + gap, line, lf, ORANGE, w)

    shot = Image.open(raw_path).convert("RGB")
    sh = h - cap_h - bottom
    sw = round(shot.width * sh / shot.height)
    shot = shot.resize((sw, sh), Image.LANCZOS)
    shot, mask = rounded(shot, corner)
    x, y = (w - sw) // 2, cap_h

    shadow = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    sm = Image.new("L", (w, h), 0)
    sm.paste(mask, (x, y + round(h * 0.008)))
    shadow.putalpha(sm.point(lambda v: v * 0.45))
    shadow = shadow.filter(ImageFilter.GaussianBlur(round(w * 0.025)))
    canvas = Image.alpha_composite(canvas, shadow)
    canvas.alpha_composite(shot, (x, y))
    # A hairline edge so a light screen does not melt into the glow.
    ImageDraw.Draw(canvas).rounded_rectangle((x, y, x + sw - 1, y + sh - 1), corner,
                                             outline=(255, 255, 255, 60), width=max(2, w // 540))
    return canvas.convert("RGB")


def frames(raw_dir, out_dir, kind, lang):
    raw_dir, out_dir = pathlib.Path(raw_dir), pathlib.Path(out_dir)
    out_dir.mkdir(parents=True, exist_ok=True)
    by_screen = {}
    for p in raw_dir.glob("*.png"):
        name = p.stem.split("-", 1)[1] if "-" in p.stem else p.stem
        by_screen[name] = p
    n = 0
    for screen in ORDER:
        if screen not in by_screen:
            print("missing", screen)
            continue
        n += 1
        out = out_dir / f"{n:02d}-{screen}.png"
        frame(by_screen[screen], screen, lang, kind).save(out, optimize=True)
        print(out)


def feature(out_path):
    """Google Play feature graphic: 1024 x 500, no transparency."""
    w, h = 1024, 500
    canvas = gradient((w, h)).convert("RGBA")
    draw = ImageDraw.Draw(canvas)
    # The sea: a few soft swells along the bottom, drawn 4x larger then
    # scaled down so the curves come out smooth.
    k = 4
    sea = Image.new("RGBA", (w * k, h * k), (0, 0, 0, 0))
    sd = ImageDraw.Draw(sea)
    for i, (amp, base, alpha) in enumerate([(10, 432, 60), (12, 456, 45), (9, 480, 32)]):
        pts = [(x * k, (base + amp * math.sin(x / 70 + i * 1.7)) * k) for x in range(0, w + 2, 2)]
        sd.line(pts, fill=(255, 255, 255, alpha), width=3 * k, joint="curve")
    canvas = Image.alpha_composite(canvas, sea.resize((w, h), Image.LANCZOS))
    icon = Image.open(ROOT / "docs/store/play-icon-512.png").convert("RGB").resize((280, 280), Image.LANCZOS)
    icon, mask = rounded(icon, 62)
    ix, iy = 96, (h - 280) // 2 - 18
    shadow = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    sm = Image.new("L", (w, h), 0)
    sm.paste(mask, (ix, iy + 10))
    shadow.putalpha(sm.point(lambda v: v * 0.45))
    canvas = Image.alpha_composite(canvas, shadow.filter(ImageFilter.GaussianBlur(14)))
    canvas.alpha_composite(icon, (ix, iy))
    draw = ImageDraw.Draw(canvas)
    draw.rounded_rectangle((ix, iy, ix + 279, iy + 279), 62, outline=(255, 255, 255, 50), width=2)
    tx = ix + 280 + 64
    title = ImageFont.truetype(str(TITLE_FONT), 190)
    sub = ImageFont.truetype(str(SUB_FONT), 64)
    small = ImageFont.truetype(str(SUB_FONT), 38)
    tb = title.getbbox("LH GO")
    draw.text((tx - tb[0], 92 - tb[1]), "LH GO", font=title, fill=(255, 255, 255))
    draw.text((tx, 92 + (tb[3] - tb[1]) + 26), "Le Havre, en direct", font=sub, fill=ORANGE)
    draw.text((tx, 92 + (tb[3] - tb[1]) + 26 + 86), "Bus · Météo · Marées · Sorties", font=small,
              fill=(255, 255, 255, 215))
    canvas.convert("RGB").save(out_path, optimize=True)
    print(out_path)


if __name__ == "__main__":
    if len(sys.argv) >= 2 and sys.argv[1] == "frames" and len(sys.argv) == 6:
        frames(*sys.argv[2:])
    elif len(sys.argv) == 3 and sys.argv[1] == "feature":
        feature(sys.argv[2])
    else:
        print(__doc__)
        sys.exit(2)
