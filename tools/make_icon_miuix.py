"""Miuix 风格的「图标与名称」自适应图标生成器。

设计：Miuix 蓝渐变底 + 白色应用卡片（内部是渐变图标与两条“名称”线）
      + 右下角蓝色圆形编辑徽章（白色铅笔）+ 少量星光。
输出：
  app/src/main/res/drawable-nodpi/ic_launcher_{background,foreground,monochrome}.png
  app/src/main/res/drawable-nodpi/brand_mark.png   (128dp 预览，用于 UI 内展示)
  docs/icon.png (512 预览)
"""
import math
import os

from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "app", "src", "main", "res", "drawable-nodpi")
DOCS = os.path.join(ROOT, "docs")
N = 432
SS = 4
S = N * SS


def lerp(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(len(a)))


def gradient(size, c0, c1, horizontal=False):
    img = Image.new("RGB", (size, size))
    px = img.load()
    for y in range(size):
        for x in range(size):
            t = x / max(1, size - 1) if horizontal else (x + y) / (2.0 * size)
            px[x, y] = lerp(c0, c1, t)
    return img.convert("RGBA")


def background():
    bg = gradient(S, (25, 64, 246), (92, 182, 255)).convert("RGBA")
    # top-left soft light
    glow = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    ImageDraw.Draw(glow).ellipse((-S * 0.35, -S * 0.45, S * 0.62, S * 0.46), fill=(180, 225, 255, 100))
    glow = glow.filter(ImageFilter.GaussianBlur(S * 0.12))
    bg = Image.alpha_composite(bg, glow)
    # bottom-right deep blue shade
    shade = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    ImageDraw.Draw(shade).ellipse((S * 0.48, S * 0.50, S * 1.6, S * 1.6), fill=(6, 17, 90, 105))
    shade = shade.filter(ImageFilter.GaussianBlur(S * 0.16))
    bg = Image.alpha_composite(bg, shade)
    return bg.convert("RGB").resize((N, N), Image.LANCZOS)


def star(draw, cx, cy, r, color):
    pts = []
    for i in range(8):
        ang = -math.pi / 2 + i * math.pi / 4
        rad = r if i % 2 == 0 else r * 0.28
        pts.append((cx + math.cos(ang) * rad, cy + math.sin(ang) * rad))
    draw.polygon(pts, fill=color)


def pencil_layer():
    """Return a 160x160 RGBA pencil pointing to the upper-right."""
    L = 160
    layer = Image.new("RGBA", (L, L), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    # drawn horizontally then rotated -45 deg (Pillow positive = CCW)
    # body: 18..112 x 82..112, eraser at left, tip at right
    d.rounded_rectangle((22, 82, 106, 112), radius=8, fill=(255, 255, 255, 255))
    # eraser cap: a slightly tinted segment
    d.rounded_rectangle((22, 82, 40, 112), radius=8, fill=(196, 228, 255, 255))
    d.rectangle((36, 82, 42, 112), fill=(255, 255, 255, 255))
    # tip triangle
    d.polygon([(106, 82), (134, 97), (106, 112)], fill=(255, 255, 255, 255))
    # small graphite tip
    d.polygon([(126, 93), (134, 97), (126, 101)], fill=(24, 58, 170, 255))
    layer = layer.rotate(45, resample=Image.BICUBIC, center=(L / 2, L / 2))
    return layer


def foreground():
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    # main tile shadow
    sh = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    sd = ImageDraw.Draw(sh)
    sd.rounded_rectangle((int(0.225 * S), int(0.255 * S), int(0.685 * S), int(0.715 * S)),
                         radius=int(0.135 * S), fill=(7, 20, 85, 120))
    sh = sh.filter(ImageFilter.GaussianBlur(S * 0.035))
    img = Image.alpha_composite(img, sh)

    d = ImageDraw.Draw(img)
    # white app tile
    tx0, ty0, tx1, ty1 = int(0.228 * S), int(0.228 * S), int(0.685 * S), int(0.685 * S)
    d.rounded_rectangle((tx0, ty0, tx1, ty1), radius=int(0.135 * S), fill=(255, 255, 255, 255))

    # inner app tile (gradient)
    ix0, iy0, ix1, iy1 = int(0.325 * S), int(0.325 * S), int(0.588 * S), int(0.588 * S)
    iw, ih = ix1 - ix0, iy1 - iy0
    inner = gradient(S, (30, 72, 255), (84, 188, 255)).resize((iw, ih), Image.LANCZOS)
    imask = Image.new("L", (iw, ih), 0)
    ImageDraw.Draw(imask).rounded_rectangle((0, 0, iw - 1, ih - 1), radius=int(0.105 * S), fill=255)
    img.paste(inner, (ix0, iy0), imask)
    d = ImageDraw.Draw(img)
    # subtle top gloss on inner tile
    gloss = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    ImageDraw.Draw(gloss).ellipse((ix0 - iw * 0.15, iy0 - ih * 0.55, ix1 + iw * 0.1, iy0 + ih * 0.35),
                                  fill=(255, 255, 255, 48))
    gloss = gloss.filter(ImageFilter.GaussianBlur(S * 0.018))
    img = Image.alpha_composite(img, gloss)
    d = ImageDraw.Draw(img)

    # “name” label: two rounded bars inside the inner tile
    bx = ix0 + iw * 0.20
    bw1, bh1 = iw * 0.60, ih * 0.125
    by = iy0 + ih * 0.28
    d.rounded_rectangle((bx, by, bx + bw1, by + bh1), radius=bh1 / 2, fill=(255, 255, 255, 255))
    by2 = iy0 + ih * 0.50
    bw2, bh2 = iw * 0.42, ih * 0.105
    d.rounded_rectangle((bx, by2, bx + bw2, by2 + bh2), radius=bh2 / 2, fill=(255, 255, 255, 235))
    # little dot as “cursor”
    rr = ih * 0.055
    d.ellipse((bx, iy0 + ih * 0.70, bx + 2 * rr, iy0 + ih * 0.70 + 2 * rr), fill=(255, 255, 255, 255))

    # badge shadow + badge
    cx, cy, radius = int(0.748 * S), int(0.748 * S), int(0.150 * S)
    bs = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    ImageDraw.Draw(bs).ellipse((cx - radius, cy - radius + S * 0.018, cx + radius, cy + radius + S * 0.018),
                               fill=(6, 16, 70, 150))
    bs = bs.filter(ImageFilter.GaussianBlur(S * 0.030))
    img = Image.alpha_composite(img, bs)
    d = ImageDraw.Draw(img)
    # white separating ring
    ring = int(0.022 * S)
    d.ellipse((cx - radius - ring, cy - radius - ring, cx + radius + ring, cy + radius + ring),
              fill=(255, 255, 255, 255))
    badge = gradient(2 * radius, (34, 82, 255), (83, 175, 255)).resize((2 * radius, 2 * radius), Image.LANCZOS)
    bm = Image.new("L", (2 * radius, 2 * radius), 0)
    ImageDraw.Draw(bm).ellipse((0, 0, 2 * radius - 1, 2 * radius - 1), fill=255)
    img.paste(badge, (cx - radius, cy - radius), bm)

    # pencil inside badge
    pl = pencil_layer().resize((int(radius * 1.62), int(radius * 1.62)), Image.LANCZOS)
    px = cx - pl.width // 2
    py = cy - pl.height // 2
    img.alpha_composite(pl, (px, py))

    # sparkles
    d = ImageDraw.Draw(img)
    star(d, int(0.795 * S), int(0.285 * S), int(0.044 * S), (255, 255, 255, 225))
    star(d, int(0.865 * S), int(0.410 * S), int(0.026 * S), (255, 255, 255, 190))
    star(d, int(0.153 * S), int(0.785 * S), int(0.030 * S), (255, 255, 255, 170))

    return img.resize((N, N), Image.LANCZOS)


def monochrome():
    """白色前景剪影（launcher 会着色）：应用卡片 + 徽章 + 透明镂空。"""
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    tx0, ty0, tx1, ty1 = int(0.228 * S), int(0.228 * S), int(0.685 * S), int(0.685 * S)
    d.rounded_rectangle((tx0, ty0, tx1, ty1), radius=int(0.135 * S), fill=(255, 255, 255, 255))
    # cut out the inner tile as an outline: draw inner tile transparent with a stroke-ish cutout
    ix0, iy0, ix1, iy1 = int(0.325 * S), int(0.325 * S), int(0.588 * S), int(0.588 * S)
    d.rounded_rectangle((ix0, iy0, ix1, iy1), radius=int(0.105 * S), fill=(0, 0, 0, 0))
    # white label bars + dot inside the cutout
    iw, ih = ix1 - ix0, iy1 - iy0
    bx = ix0 + iw * 0.20
    bw1, bh1 = iw * 0.60, ih * 0.125
    by = iy0 + ih * 0.28
    d.rounded_rectangle((bx, by, bx + bw1, by + bh1), radius=bh1 / 2, fill=(255, 255, 255, 255))
    by2 = iy0 + ih * 0.50
    bw2, bh2 = iw * 0.42, ih * 0.105
    d.rounded_rectangle((bx, by2, bx + bw2, by2 + bh2), radius=bh2 / 2, fill=(255, 255, 255, 235))
    rr = ih * 0.055
    d.ellipse((bx, iy0 + ih * 0.70, bx + 2 * rr, iy0 + ih * 0.70 + 2 * rr), fill=(255, 255, 255, 255))

    # badge: white circle with a transparent cut-out ring/pencil? Use opaque circle and cut out pencil silhouette.
    cx, cy, radius = int(0.748 * S), int(0.748 * S), int(0.150 * S)
    d.ellipse((cx - radius, cy - radius, cx + radius, cy + radius), fill=(255, 255, 255, 255))
    # Create pencil as transparent mask: draw opaque white then cut using a temp layer.
    pl = pencil_layer().resize((int(radius * 1.62), int(radius * 1.62)), Image.LANCZOS)
    # make a mask from the pencil RGB alpha; draw its shape with alpha 0 over badge
    alpha = pl.getchannel("A")
    # To make a bigger, simpler cut-out pencil: threshold alpha and paste a "cut" by setting alpha 0.
    # Create a mask of white for the pencil, scaled up slightly for visibility.
    cut = Image.new("L", (S, S), 0)
    cut.paste(pl.getchannel("A"), (cx - pl.width // 2, cy - pl.height // 2))
    # expand cut a little so the pencil clearly reads in monochrome
    cut = cut.filter(ImageFilter.MaxFilter(11))
    pix = img.load()
    cutpix = cut.load()
    for y in range(S):
        for x in range(S):
            if cutpix[x, y] > 128:
                r, g, b, a = pix[x, y]
                pix[x, y] = (r, g, b, 0)

    # sparkles (solid white)
    d = ImageDraw.Draw(img)
    star(d, int(0.795 * S), int(0.285 * S), int(0.044 * S), (255, 255, 255, 255))
    star(d, int(0.865 * S), int(0.410 * S), int(0.026 * S), (255, 255, 255, 255))
    star(d, int(0.153 * S), int(0.785 * S), int(0.030 * S), (255, 255, 255, 255))
    return img.resize((N, N), Image.LANCZOS)


# ---- squircle preview mask matching the Default theme ConfigIconMask path ----
def cubic(p0, p1, p2, p3, steps=24):
    out = []
    for i in range(1, steps + 1):
        t = i / steps
        mt = 1 - t
        x = mt**3 * p0[0] + 3 * mt**2 * t * p1[0] + 3 * mt * t**2 * p2[0] + t**3 * p3[0]
        y = mt**3 * p0[1] + 3 * mt**2 * t * p1[1] + 3 * mt * t**2 * p2[1] + t**3 * p3[1]
        out.append((x, y))
    return out


def mask_path_points():
    p = []
    p += [(0, 42.7)]
    p += cubic((0, 42.7), (0, 27.7), (0, 20.3), (2.9, 14.6))
    p += cubic((2.9, 14.6), (5.5, 9.5), (9.5, 5.5), (14.6, 2.9))
    p += cubic((14.6, 2.9), (20.3, 0), (27.7, 0), (42.7, 0))
    p += [(57.3, 0)]
    p += cubic((57.3, 0), (72.3, 0), (79.7, 0), (85.4, 2.9))
    p += cubic((85.4, 2.9), (90.5, 5.5), (94.5, 9.5), (97.1, 14.6))
    p += cubic((97.1, 14.6), (100, 20.3), (100, 27.7), (100, 42.7))
    p += [(100, 57.3)]
    p += cubic((100, 57.3), (100, 72.3), (100, 79.7), (97.1, 85.4))
    p += cubic((97.1, 85.4), (94.5, 90.5), (90.5, 94.5), (85.4, 97.1))
    p += cubic((85.4, 97.1), (79.7, 100), (72.3, 100), (57.3, 100))
    p += [(42.7, 100)]
    p += cubic((42.7, 100), (27.7, 100), (20.3, 100), (14.6, 97.1))
    p += cubic((14.6, 97.1), (9.5, 94.5), (5.5, 90.5), (2.9, 85.4))
    p += cubic((2.9, 85.4), (0, 79.7), (0, 72.3), (0, 57.3))
    return p


def squircle_mask(size):
    m = Image.new("L", (size, size), 0)
    pts = [(x / 100 * size, y / 100 * size) for x, y in mask_path_points()]
    ImageDraw.Draw(m).polygon(pts, fill=255)
    return m


def preview(bg, fg):
    full = Image.alpha_composite(bg.convert("RGBA"), fg).resize((512, 512), Image.LANCZOS)
    out = Image.new("RGBA", (512, 512), (0, 0, 0, 0))
    out.paste(full, (0, 0), squircle_mask(512))
    return out


def main():
    os.makedirs(RES, exist_ok=True)
    os.makedirs(DOCS, exist_ok=True)
    bg = background()
    fg = foreground()
    mono = monochrome()
    bg.save(os.path.join(RES, "ic_launcher_background.png"), optimize=True)
    fg.save(os.path.join(RES, "ic_launcher_foreground.png"), optimize=True)
    mono.save(os.path.join(RES, "ic_launcher_monochrome.png"), optimize=True)
    prev = preview(bg, fg)
    prev.save(os.path.join(DOCS, "icon.png"), optimize=True)
    prev.resize((144, 144), Image.LANCZOS).save(os.path.join(RES, "brand_mark.png"), optimize=True)
    print("wrote icons to", RES)
    print("wrote preview", os.path.join(DOCS, "icon.png"))


if __name__ == "__main__":
    main()
