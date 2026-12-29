"""Render the README illustrations with Pillow 13 from the repository root."""
from pathlib import Path
from math import cos, sin, pi
from PIL import Image, ImageDraw, ImageFont

out = Path("docs/images")
res = Path("app/src/main/res")
ink, blue, cream = "#192846", "#3452df", "#fff8e9"
yellow, mint, coral = "#ffcf52", "#89e7c1", "#ff8e7c"


def font(size, hand=False, weight=None):
    f = ImageFont.truetype(res / "font" / ("caveat.ttf" if hand else "nunito.ttf"), size)
    f.set_variation_by_axes([weight or (700 if hand else 900)])
    return f


def paper(w, h, color=cream, dot="#d9d2bd"):
    im = Image.new("RGB", (w, h), color)
    d = ImageDraw.Draw(im)
    for x in range(14, w, 28):
        for y in range(14, h, 28):
            d.ellipse((x, y, x+2, y+2), dot)
    return im


def paste(im, sticker, x, y, angle):
    s = sticker.rotate(angle, Image.Resampling.BICUBIC, expand=True)
    im.paste(s, (int(x-s.width/2), int(y-s.height/2)), s)


def sparkle(d, x, y, r, color):
    d.polygon([(x+r*cos(i*pi/4)*(1 if i % 2 == 0 else .28),
                y+r*sin(i*pi/4)*(1 if i % 2 == 0 else .28)) for i in range(8)], color)


def tape(im, x, y, angle):
    strip = Image.new("RGBA", (152, 45), "#ffda78e3")
    d = ImageDraw.Draw(strip)
    for i in range(0, 202, 20):
        d.line((i, 0, i-36, 45), "#fff1bcda", 7)
    paste(im, strip, x, y, angle)


def cover(phase=0):
    im = paper(1600, 650)
    d = ImageDraw.Draw(im)
    for i, (letter, angle, color) in enumerate(zip("VOZO", (8, -5, 6, -8), (blue, yellow, coral, mint))):
        tile = Image.new("RGBA", (163, 196))
        t = ImageDraw.Draw(tile)
        t.rounded_rectangle((12, 17, 158, 190), 17, ink)
        t.rounded_rectangle((6, 7, 152, 180), 17, color, ink, 5)
        t.text((79, 98), letter, "white" if i == 0 else ink, font(147, weight=1000), anchor="mm")
        lift = sin(pi*min(1,max(0,(phase-.08*i)/.22)))**2
        paste(im, tile, 166+141*i, 210-4*i-33*lift, angle+(-1)**i*7*lift)
    d.text((86, 350), "Offline, together.", ink, font(81, True), anchor="lt")
    stroke = [(90, 454), (280, 443), (493, 447), (557, 456)]
    progress = min(1, max(0, (phase-.46)/.19)) if .40 <= phase < .65 else 1
    if .32 < phase < .40:
        progress = (.40-phase)/.08
    for i, ((x, y), (u, v)) in enumerate(zip(stroke, stroke[1:])):
        t = min(1, max(0, progress*3-i))
        if t:
            d.line([(x, y), (x+(u-x)*t, y+(v-y)*t)], coral, 9)
    d.text((91, 507), "Bluetooth mesh messenger", blue, font(40), anchor="lt")
    card = Image.new("RGBA", (779, 498))
    t = ImageDraw.Draw(card)
    t.rectangle((8, 10, 777, 497), ink)
    t.rectangle((0, 0, 768, 487), "white", ink, 4)
    card.paste(Image.open(res/"drawable-nodpi/postcard.jpg").resize((728, 379)), (20, 20))
    t.text((384, 438), "No signal? No problem.", ink, font(52, True), anchor="mm")
    paste(im, card, 1150, 321, -4)
    tape(im, 837, 76, 25)
    tape(im, 1458, 114, -24)
    for x, y, r, c in [(65, 74, 27, blue), (697, 320, 28, yellow), (663, 362, 13, ink),
                       (1521, 595, 30, coral), (736, 558, 32, blue)]:
        sparkle(d, x, y, r*(.76+.24*cos(4*pi*phase+x)), c)
    return im


def screens():
    im = paper(1536, 1148, "#dfeaff", "#bbccee")
    d = ImageDraw.Draw(im)
    for i, (name, title) in enumerate([("chats", "01   Find your people"), ("conversation", "02   Send a note"),
                                       ("mesh", "03   Trace the route")]):
        shot = Image.open(out/f"{name}.png").convert("RGB")
        x = 77+i*493
        d.rounded_rectangle((x-8, 82, x+413, 989), 40, ink)
        mask = Image.new("L", (405, 878))
        ImageDraw.Draw(mask).rounded_rectangle((0, 0, 404, 877), 30, 255)
        im.paste(shot.resize(mask.size, Image.Resampling.LANCZOS), (x, 90), mask)
        tape(im, x+198, 77, 5 if i != 1 else -6)
        d.text((x+203, 1052), title, ink, font(45, True), anchor="mm")
    im.save(out/"screens.png", optimize=True)


def relay():
    base = paper(1080, 352)
    d = ImageDraw.Draw(base)
    for x in range(169, 911, 18):
        d.line((x, 161, x+8, 161), blue, 3)
    for x, label, role, color in [(140, "Mira", "Sender", coral), (540, "Aman", "Relay", yellow),
                                   (940, "Zoya", "Recipient", mint)]:
        d.ellipse((x-56, 108, x+60, 224), ink)
        d.ellipse((x-58, 103, x+56, 217), color, ink, 4)
        for eye in (-19, 17):
            d.ellipse((x+eye-4, 141, x+eye+4, 156), ink)
        d.arc((x-19, 153, x+17, 182), 10, 170, ink, 4)
        d.text((x, 254), label, ink, font(41, True), anchor="mm")
        d.text((x, 300), role, blue, font(22), anchor="mm")
    for x, label in [(340, "Morning"), (740, "Later")]:
        d.text((x, 59), label, ink, font(28), anchor="mm")
    frames = []
    for i in range(64):
        im = base.copy()
        draw = ImageDraw.Draw(im)
        step = min(1, max(0, (i-4)/20)) + min(1, max(0, (i-34)/20))
        x, y = int(140+400*step), int(105-22*abs(sin(pi*step)))
        if step == 2:
            draw.line([(x-21, y-6), (x-6, y+7), (x+24, y-24)], blue, 9)
            sparkle(draw, x+64, y, 18, yellow)
        else:
            draw.rounded_rectangle((x-33, y-22, x+33, y+22), 6, "white", ink, 4)
            draw.line([(x-31, y-20), (x, y+4), (x+31, y-20)], ink, 4)
            if step == 1:
                sparkle(draw, x+55, y-15, 14, blue)
        frames.append(im.quantize(64, dither=Image.Dither.NONE))
    frames[0].save(out/"relay.gif", save_all=True, append_images=frames[1:], loop=0, duration=80, optimize=True)


if __name__ == "__main__":
    cover().save(out/"cover.jpg", quality=94, subsampling=0, optimize=True)
    screens()
    relay()
